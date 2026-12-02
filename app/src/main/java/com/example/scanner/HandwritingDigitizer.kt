package com.example.scanner

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.GeminiOcrEngine
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

enum class HandwritingStyle(val label: String, val description: String) {
    SMART_DOCUMENT("Smart Document", "Structured title, headings & bullet lists"),
    CLEAN_NOTE("Clean Note", "Natural letter/note layout with paragraphs"),
    EXACT_TRANSCRIPTION("Exact Text", "Line-by-line transcription as written")
}

enum class HandwritingLanguage(val label: String, val promptHint: String) {
    AUTO("Auto-Detect", "The handwriting may be in English, Burmese (Myanmar Unicode), or a mix of languages."),
    MYANMAR_ENGLISH("Myanmar + Eng", "The handwriting is primarily in Burmese (Myanmar Unicode script) and/or English."),
    ENGLISH("English", "The handwriting is in English.")
}

enum class TypedFontStyle(val label: String) {
    MODERN_SANS("Modern Sans"),
    CLASSIC_SERIF("Classic Serif"),
    TYPEWRITER_MONO("Typewriter")
}

enum class TypedTextSize(val label: String, val bodySp: Float) {
    COMPACT("Compact", 10.5f),
    STANDARD("Standard", 12f),
    LARGE("Large", 14f)
}

sealed interface HandwritingResult {
    data class Success(
        val formattedText: String,
        val pagesProcessed: Int,
        val wordCount: Int
    ) : HandwritingResult

    data class Error(
        val message: String,
        val isMissingApiKey: Boolean = false
    ) : HandwritingResult
}

object HandwritingDigitizer {

    private const val TAG = "HandwritingDigitizer"
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    fun isApiKeyConfigured(): Boolean {
        val key = BuildConfig.GEMINI_API_KEY
        return !key.isNullOrBlank() && key != "MY_GEMINI_API_KEY"
    }

    fun digitizeHandwrittenImages(
        context: Context,
        imageUris: List<Uri>,
        style: HandwritingStyle,
        language: HandwritingLanguage,
        fixSpelling: Boolean,
        onProgress: (current: Int, total: Int, status: String) -> Unit
    ): HandwritingResult {
        if (imageUris.isEmpty()) {
            return HandwritingResult.Error("Please scan or select at least one handwritten page.")
        }

        val apiKey = BuildConfig.GEMINI_API_KEY?.trim().orEmpty()
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return HandwritingResult.Error(
                message = "Gemini API key is required to transcribe handwriting. Add GEMINI_API_KEY in the AI Studio Secrets panel, or write/paste your text manually in the Edit tab.",
                isMissingApiKey = true
            )
        }

        val combinedPages = StringBuilder()
        var processed = 0

        for ((index, uri) in imageUris.withIndex()) {
            val pageNum = index + 1
            onProgress(pageNum, imageUris.size, "Enhancing handwritten page $pageNum of ${imageUris.size}...")

            val rawBmp = ScanImageProcessor.decodeCorrectedBitmap(context, uri, 2048)
                ?: return HandwritingResult.Error("Could not read image for page $pageNum.")

            // Enhance contrast slightly so faint pencil or pen strokes are clearer
            val enhancedBmp = ScanImageProcessor.applyColorFilter(rawBmp, ScanFilterMode.AUTO_ENHANCE)
            if (enhancedBmp !== rawBmp) {
                rawBmp.recycle()
            }

            onProgress(pageNum, imageUris.size, "Converting handwriting on page $pageNum into typed text...")

            val pageText = try {
                callGeminiHandwritingVision(
                    bitmap = enhancedBmp,
                    apiKey = apiKey,
                    style = style,
                    language = language,
                    fixSpelling = fixSpelling,
                    pageNumber = pageNum,
                    totalPages = imageUris.size
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed transcribing page $pageNum", e)
                enhancedBmp.recycle()
                return HandwritingResult.Error(e.localizedMessage ?: "Handwriting recognition failed.")
            }

            enhancedBmp.recycle()

            if (pageText.isBlank()) {
                return HandwritingResult.Error("No readable handwriting found on page $pageNum.")
            }

            if (combinedPages.isNotEmpty()) {
                combinedPages.append("\n\n---\n\n")
            }
            combinedPages.append(pageText.trim())
            processed++
        }

        val finalStr = combinedPages.toString().trim()
        val words = if (finalStr.isEmpty()) 0 else finalStr.split(Regex("\\s+")).size
        return HandwritingResult.Success(
            formattedText = finalStr,
            pagesProcessed = processed,
            wordCount = words
        )
    }

    internal fun buildHandwritingPrompt(
        style: HandwritingStyle,
        language: HandwritingLanguage,
        fixSpelling: Boolean,
        pageNumber: Int,
        totalPages: Int
    ): String {
        val styleInstructions = when (style) {
            HandwritingStyle.SMART_DOCUMENT -> """
                Format the output as a clean, professional computer-typed document:
                - Use "# Title" on the first line if there is a clear document title or subject (only on page 1 if multi-page).
                - Use "## Heading" for section headers or underlined handwritten headings.
                - Use "- item" for bullet lists or dashed/starred handwritten lists.
                - Use "1. item" for numbered lists.
                - Group broken handwritten lines into clean, well-formed paragraphs.
            """.trimIndent()
            HandwritingStyle.CLEAN_NOTE -> """
                Format the output as a neat, computer-typed note or letter:
                - Keep dates, salutations, paragraphs, and sign-offs neatly aligned.
                - Join wrapped handwritten lines within the same paragraph into smooth sentences.
                - Use "- item" only if the writer wrote an explicit list.
            """.trimIndent()
            HandwritingStyle.EXACT_TRANSCRIPTION -> """
                Transcribe the handwritten text faithfully line-by-line, preserving the original structure and line breaks as plain typed text without adding headings or markdown symbols.
            """.trimIndent()
        }

        val spellingInstruction = if (fixSpelling) {
            "Carefully correct obvious handwritten spelling mistakes, broken hyphenations, and missing punctuation while strictly preserving the writer's exact meaning and terminology. Ignore crossed-out words."
        } else {
            "Preserve the exact wording and spelling as handwritten. Ignore crossed-out words."
        }

        val pageContext = if (totalPages > 1) "This is page $pageNumber of $totalPages." else ""

        return """
            You are an expert Handwriting-to-Digital-Document transcriber and typesetter.
            Read all handwritten text from the image accurately and convert it into clean, computer-typed Unicode text.
            ${language.promptHint}
            $pageContext
            $styleInstructions
            $spellingInstruction
            Return ONLY the clean transcribed document text with no introductory remarks, explanations, or surrounding markdown code fences (```).
        """.trimIndent()
    }

    private fun callGeminiHandwritingVision(
        bitmap: Bitmap,
        apiKey: String,
        style: HandwritingStyle,
        language: HandwritingLanguage,
        fixSpelling: Boolean,
        pageNumber: Int,
        totalPages: Int
    ): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, baos)
        val base64Image = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

        val prompt = buildHandwritingPrompt(style, language, fixSpelling, pageNumber, totalPages)

        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", base64Image)
                )
            )
        }

        val requestJson = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("temperature", 0.15))

        val url = "https://generativelanguage.googleapis.com/v1beta/models/${GeminiOcrEngine.GEMINI_MODEL}:generateContent?key=$apiKey"
        val body = requestJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(url)
            .post(body)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val responseString = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiErrorMsg = try {
                    JSONObject(responseString).optJSONObject("error")?.optString("message")
                } catch (_: Exception) {
                    null
                }
                throw RuntimeException(
                    apiErrorMsg?.takeIf { it.isNotBlank() }
                        ?: "Gemini API Error (${response.code})"
                )
            }

            val respObj = JSONObject(responseString)
            val candidates = respObj.optJSONArray("candidates")
            if (candidates != null && candidates.length() > 0) {
                val content = candidates.getJSONObject(0).optJSONObject("content")
                val respParts = content?.optJSONArray("parts")
                if (respParts != null) {
                    val out = StringBuilder()
                    for (i in 0 until respParts.length()) {
                        val part = respParts.getJSONObject(i)
                        if (part.has("text")) {
                            out.append(part.getString("text"))
                        }
                    }
                    var clean = out.toString().trim()
                    if (clean.startsWith("```") && clean.endsWith("```")) {
                        clean = clean.replace(Regex("^```[a-zA-Z]*\\n?"), "").replace(Regex("\\n?```$"), "")
                    }
                    return clean.trim()
                }
            }
        }

        return ""
    }
}
