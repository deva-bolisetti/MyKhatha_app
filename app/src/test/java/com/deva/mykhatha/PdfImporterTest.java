package com.deva.mykhatha;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class PdfImporterTest {

    @Test
    public void testParseSampleKhatabookPdfText() throws Exception {
        String sampleText = "Raju Statement\n" +
                "Phone Number: 8919290069\n" +
                "(21 Mar 2025 - 24 Oct 2026)\n" +
                "Opening Balance\n" +
                "₹0.00\n" +
                "(on 21 Mar 2025)\n" +
                "Total Debit(-)\n" +
                "₹8,33,032.00\n" +
                "Total Credit(+)\n" +
                "₹8,28,587.00\n" +
                "Net Balance\n" +
                "₹4,445.00 Dr\n" +
                "(Raju will give)\n" +
                "No. of Entries: 340 (All)\n" +
                "Date Details Debit(-) Credit(+) Balance\n" +
                "21 March 2025 (Opening Balance: 0.00)\n" +
                "21 Mar 3,868.00 3,868.00 Dr\n" +
                "22 Mar 9,448.00 13,316.00 Dr\n" +
                "22 Mar 94.00 13,222.00 Dr\n" +
                "23 Mar 9,000.00 4,222.00 Dr\n" +
                "23 Mar 6,609.00 10,831.00 Dr\n";

        JSONObject result = PdfImporter.parsePdfText(sampleText);

        assertTrue(result.getBoolean("success"));
        assertEquals("Raju", result.getString("customerName"));
        assertEquals("8919290069", result.getString("phone"));

        JSONArray entries = result.getJSONArray("entries");
        assertEquals(5, entries.length());

        // Entry 1: 3868.00 Gave (Debit)
        JSONObject e1 = entries.getJSONObject(0);
        assertEquals(386800, e1.getLong("amt"));
        assertEquals("gave", e1.getString("type"));

        // Entry 2: 9448.00 Gave
        JSONObject e2 = entries.getJSONObject(1);
        assertEquals(944800, e2.getLong("amt"));
        assertEquals("gave", e2.getString("type"));

        // Entry 3: 94.00 Got (Credit)
        JSONObject e3 = entries.getJSONObject(2);
        assertEquals(9400, e3.getLong("amt"));
        assertEquals("got", e3.getString("type"));

        // Entry 4: 9000.00 Got (Credit)
        JSONObject e4 = entries.getJSONObject(3);
        assertEquals(900000, e4.getLong("amt"));
        assertEquals("got", e4.getString("type"));

        // Entry 5: 6609.00 Gave (Debit)
        JSONObject e5 = entries.getJSONObject(4);
        assertEquals(660900, e5.getLong("amt"));
        assertEquals("gave", e5.getString("type"));
    }

    @Test
    public void testCustomerNameFromOwnExportedStatement() throws Exception {
        // Layout produced by PdfGenerator: a "Ledger Statement" header precedes
        // the "Customer: <name>" label, which used to be mis-detected as "Ledger".
        String sampleText = "MY KHATHA\n" +
                "Ledger Statement\n" +
                "Date: 20 Nov 2026, 06:55 pm\n" +
                "Customer: Raju\n" +
                "Status: You will get Rs. 1,500.50\n" +
                "Date Note Gave (Dr) Got (Cr) Balance\n" +
                "20 Nov 2026 Cement bags Rs. 1,500.50 - Rs. 1,500.50 Dr\n" +
                "TOTAL Rs. 1,500.50 - Rs. 1,500.50 Dr\n" +
                "Generated via My Khatha App Page 1\n";

        JSONObject result = PdfImporter.parsePdfText(sampleText);

        assertTrue(result.getBoolean("success"));
        assertEquals("Raju", result.getString("customerName"));

        JSONArray entries = result.getJSONArray("entries");
        assertEquals(1, entries.length());
        assertEquals(150050, entries.getJSONObject(0).getLong("amt"));
        assertEquals("gave", entries.getJSONObject(0).getString("type"));
    }

    @Test
    public void testTransactionNoteWithStatementWordIsNotSkipped() throws Exception {
        String sampleText = "Raju Statement\n" +
                "Phone Number: 8919290069\n" +
                "Date Details Debit(-) Credit(+) Balance\n" +
                "21 Mar Bank statement charges 250.00 250.00 Dr\n" +
                "22 Mar 100.00 150.00 Dr\n";

        JSONObject result = PdfImporter.parsePdfText(sampleText);

        assertTrue(result.getBoolean("success"));
        assertEquals("Raju", result.getString("customerName"));

        JSONArray entries = result.getJSONArray("entries");
        assertEquals(2, entries.length());
        assertEquals(25000, entries.getJSONObject(0).getLong("amt"));
        assertEquals(10000, entries.getJSONObject(1).getLong("amt"));
    }

    @Test
    public void testGenericHeaderDoesNotBecomeCustomerName() throws Exception {
        String sampleText = "Account Statement\n" +
                "Date Details Debit(-) Credit(+) Balance\n" +
                "21 Mar 500.00 500.00 Dr\n";

        JSONObject result = PdfImporter.parsePdfText(sampleText);

        assertTrue(result.getBoolean("success"));
        assertEquals("Imported Customer", result.getString("customerName"));
    }
}
