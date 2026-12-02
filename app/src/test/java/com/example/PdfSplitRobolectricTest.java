package com.example;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {34})
public class PdfSplitRobolectricTest {

    @Test
    public void testParseCustomRangeGroups_standardRanges() {
        List<List<Integer>> groups = PdfEngine.parseCustomRangeGroups("1-2, 3-4", 4);
        Assert.assertEquals(2, groups.size());
        Assert.assertEquals(2, groups.get(0).size());
        Assert.assertEquals(Integer.valueOf(1), groups.get(0).get(0));
        Assert.assertEquals(Integer.valueOf(2), groups.get(0).get(1));
        Assert.assertEquals(Integer.valueOf(3), groups.get(1).get(0));
        Assert.assertEquals(Integer.valueOf(4), groups.get(1).get(1));
    }

    @Test
    public void testParseCustomRangeGroups_individualPagesAndSemicolons() {
        List<List<Integer>> groups = PdfEngine.parseCustomRangeGroups("1, 3; 4", 4);
        Assert.assertEquals(3, groups.size());
        Assert.assertEquals(1, groups.get(0).size());
        Assert.assertEquals(Integer.valueOf(1), groups.get(0).get(0));
        Assert.assertEquals(Integer.valueOf(3), groups.get(1).get(0));
        Assert.assertEquals(Integer.valueOf(4), groups.get(2).get(0));
    }

    @Test
    public void testParseCustomRangeGroups_outOfBoundsClamped() {
        // Range 2-10 with maxPages = 4 should clamp to 2..4
        List<List<Integer>> groups = PdfEngine.parseCustomRangeGroups("2-10", 4);
        Assert.assertEquals(1, groups.size());
        Assert.assertEquals(3, groups.get(0).size()); // 2, 3, 4
        Assert.assertEquals(Integer.valueOf(2), groups.get(0).get(0));
        Assert.assertEquals(Integer.valueOf(3), groups.get(0).get(1));
        Assert.assertEquals(Integer.valueOf(4), groups.get(0).get(2));
    }

    @Test
    public void testParseCustomRangeGroups_emptyInputReturnsEmpty() {
        List<List<Integer>> groups = PdfEngine.parseCustomRangeGroups("", 4);
        Assert.assertEquals(0, groups.size());
    }

    @Test
    public void testSanitizeBaseFileName() {
        Assert.assertEquals("Valid_Doc", PdfEngine.sanitizeBaseFileName("Valid Doc.pdf"));
        Assert.assertEquals("Quarterly_Report_2026", PdfEngine.sanitizeBaseFileName("Quarterly Report 2026.pdf"));
        Assert.assertEquals("Simple", PdfEngine.sanitizeBaseFileName("Simple"));
        Assert.assertEquals("Split", PdfEngine.sanitizeBaseFileName(""));
        Assert.assertEquals("Split", PdfEngine.sanitizeBaseFileName(null));
    }
}
