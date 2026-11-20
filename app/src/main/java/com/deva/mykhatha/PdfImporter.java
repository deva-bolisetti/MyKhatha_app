package com.deva.mykhatha;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.util.Log;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PdfImporter {

    private static final String TAG = "PdfImporter";

    // Import bounds: a statement is a few pages of text. Anything far beyond this
    // is not a customer statement and must not be able to exhaust the heap.
    private static final long MAX_PDF_BYTES = 20L * 1024 * 1024;
    private static final int MAX_PDF_PAGES = 200;

    private static final Set<String> GENERIC_NAMES = new HashSet<>(Arrays.asList(
            "ledger", "statement", "ledger statement", "account", "account statement",
            "my khata", "my khatha", "khatabook", "customer statement", "summary"
    ));

    private static final String[] NAME_LABELS = {
            "Customer\\s*Name", "Customer", "Party\\s*Name", "Party", "Name"
    };

    private static final String[] GENERIC_TOKENS = {
            "statement", "ledger", "khata", "khatha", "khatabook", "account",
            "balance", "total", "debit", "credit", "summary", "report",
            "generated", "phone", "mobile", "contact", "page "
    };

    private static final Map<String, Integer> MONTH_MAP = new HashMap<>();

    private static final Pattern STARTS_WITH_DATE =
            Pattern.compile("^(\\d{1,2})\\s+([A-Za-z]{3,9})\\b");

    private static final Pattern CARRY_FORWARD_ROW =
            Pattern.compile("\\(\\s*(?:opening|closing)\\s+balance\\b");

    static {
        MONTH_MAP.put("jan", Calendar.JANUARY);
        MONTH_MAP.put("feb", Calendar.FEBRUARY);
        MONTH_MAP.put("mar", Calendar.MARCH);
        MONTH_MAP.put("apr", Calendar.APRIL);
        MONTH_MAP.put("may", Calendar.MAY);
        MONTH_MAP.put("jun", Calendar.JUNE);
        MONTH_MAP.put("jul", Calendar.JULY);
        MONTH_MAP.put("aug", Calendar.AUGUST);
        MONTH_MAP.put("sep", Calendar.SEPTEMBER);
        MONTH_MAP.put("oct", Calendar.OCTOBER);
        MONTH_MAP.put("nov", Calendar.NOVEMBER);
        MONTH_MAP.put("dec", Calendar.DECEMBER);
    }

    public static JSONObject parsePdf(Context context, Uri uri) {
        JSONObject result = new JSONObject();
        InputStream inputStream = null;
        PDDocument document = null;
        try {
            PDFBoxResourceLoader.init(context.getApplicationContext());

            // The document comes from an arbitrary provider, so bound the work a
            // single file can force: reject oversized files, and page anything
            // PDFBox needs to disk instead of inflating it all in the heap.
            if (!isWithinSizeLimit(context, uri)) {
                result.put("success", false);
                result.put("error", "PDF is too large to import (limit " + (MAX_PDF_BYTES / (1024 * 1024)) + " MB).");
                return result;
            }

            inputStream = context.getContentResolver().openInputStream(uri);
            if (inputStream == null) {
                result.put("success", false);
                result.put("error", "Failed to open PDF file.");
                return result;
            }

            document = PDDocument.load(inputStream, MemoryUsageSetting.setupTempFileOnly());
            if (document.getNumberOfPages() > MAX_PDF_PAGES) {
                result.put("success", false);
                result.put("error", "PDF has too many pages to import (limit " + MAX_PDF_PAGES + ").");
                return result;
            }

            PDFTextStripper stripper = new PDFTextStripper();
            String pdfText = stripper.getText(document);

            if (pdfText == null || pdfText.trim().isEmpty()) {
                result.put("success", false);
                result.put("error", "No readable text found in PDF.");
                return result;
            }

            return parsePdfText(pdfText);

        } catch (OutOfMemoryError oom) {
            Log.e(TAG, "PDF import ran out of memory", oom);
            try {
                result.put("success", false);
                result.put("error", "PDF is too large to process on this device.");
            } catch (Exception ignored) {}
            return result;
        } catch (Exception e) {
            Log.e(TAG, "Error reading PDF", e);
            try {
                result.put("success", false);
                result.put("error", "Error reading PDF: " + e.getLocalizedMessage());
            } catch (Exception ignored) {}
            return result;
        } finally {
            closeQuietly(document);
            closeQuietly(inputStream);
        }
    }

    /**
     * Asks the content provider for the size up front. Providers that cannot
     * report a length return -1, in which case the file is read and the page
     * limit still bounds the work; stream marking is not used because the
     * streams returned for content:// URIs are not markable.
     */
    private static boolean isWithinSizeLimit(Context context, Uri uri) {
        try (AssetFileDescriptor descriptor =
                     context.getContentResolver().openAssetFileDescriptor(uri, "r")) {
            if (descriptor == null) return true;
            long length = descriptor.getLength();
            return length < 0 || length <= MAX_PDF_BYTES;
        } catch (Exception e) {
            return true;
        }
    }

    private static void closeQuietly(Object closeable) {
        try {
            if (closeable instanceof PDDocument) {
                ((PDDocument) closeable).close();
            } else if (closeable instanceof InputStream) {
                ((InputStream) closeable).close();
            }
        } catch (Exception ignored) {}
    }

    public static JSONObject parsePdfText(String pdfText) {
        JSONObject result = new JSONObject();
        try {
            // Extract Customer Name
            String customerName = extractCustomerName(pdfText);

            // Extract Phone Number
            String phone = "";
            Pattern phonePattern = Pattern.compile("(?:Phone Number|Phone|Mobile|Contact):?\\s*([\\d\\s\\+\\-]{10,15})", Pattern.CASE_INSENSITIVE);
            Matcher phoneMatcher = phonePattern.matcher(pdfText);
            if (phoneMatcher.find()) {
                phone = phoneMatcher.group(1).trim();
            }

            String[] lines = pdfText.split("\\r?\\n");
            int currYear = Calendar.getInstance().get(Calendar.YEAR);
            List<ParsedEntry> rawEntries = new ArrayList<>();

            // Parse entry lines
            Pattern yearPattern = Pattern.compile("\\b(20\\d\\d)\\b");
            Pattern datePattern = Pattern.compile("^(\\d{1,2})\\s+([A-Za-z]{3,9})\\b\\s*(.*)$");
            Pattern amountPattern = Pattern.compile("₹?\\s*([\\d,]+\\.\\d{2})\\s*(Dr|Cr)?");

            for (String line : lines) {
                line = line.trim();
                if (line.isEmpty()) continue;

                // Check for year updates
                Matcher yrM = yearPattern.matcher(line);
                if (yrM.find()) {
                    if (!line.contains("Total") && !line.contains("Page ") && !line.contains("Report Generated") && !line.contains("Help:")) {
                        try {
                            currYear = Integer.parseInt(yrM.group(1));
                        } catch (Exception ignored) {}
                    }
                }

                // Skip header/footer/total lines
                if (isSkipLine(line)) {
                    continue;
                }

                Matcher dateM = datePattern.matcher(line);
                if (dateM.find()) {
                    int day = Integer.parseInt(dateM.group(1));
                    String monStr = dateM.group(2).substring(0, 3).toLowerCase(Locale.ROOT);
                    String rest = dateM.group(3);

                    if (!MONTH_MAP.containsKey(monStr)) {
                        continue;
                    }
                    int month = MONTH_MAP.get(monStr);

                    Matcher amtM = amountPattern.matcher(rest);
                    List<Double> amounts = new ArrayList<>();
                    String drCr = "Dr";
                    int firstAmtStart = -1;

                    while (amtM.find()) {
                        if (firstAmtStart == -1) {
                            firstAmtStart = amtM.start();
                        }
                        String amtStr = amtM.group(1).replace(",", "");
                        try {
                            amounts.add(Double.parseDouble(amtStr));
                        } catch (Exception ignored) {}

                        if (amtM.group(2) != null) {
                            drCr = amtM.group(2);
                        }
                    }

                    if (!amounts.isEmpty()) {
                        String details = "";
                        if (firstAmtStart > 0) {
                            details = rest.substring(0, firstAmtStart).trim();
                        }

                        Calendar cal = Calendar.getInstance();
                        cal.set(Calendar.YEAR, currYear);
                        cal.set(Calendar.MONTH, month);
                        cal.set(Calendar.DAY_OF_MONTH, day);
                        cal.set(Calendar.HOUR_OF_DAY, 12);
                        cal.set(Calendar.MINUTE, 0);
                        cal.set(Calendar.SECOND, 0);
                        cal.set(Calendar.MILLISECOND, 0);

                        ParsedEntry entry = new ParsedEntry();
                        entry.timestamp = cal.getTimeInMillis();
                        entry.amounts = amounts;
                        entry.drCr = drCr;
                        entry.details = details;
                        rawEntries.add(entry);
                    }
                }
            }

            if (rawEntries.isEmpty()) {
                result.put("success", false);
                result.put("error", "No valid customer transactions found in the PDF file.");
                return result;
            }

            // Calculate Gave/Got types using running balances
            double prevBal = 0.0;
            JSONArray entriesArray = new JSONArray();

            for (ParsedEntry pe : rawEntries) {
                String type = "gave";
                double txAmt = 0.0;

                if (pe.amounts.size() >= 3) {
                    double debit = pe.amounts.get(0);
                    double credit = pe.amounts.get(1);
                    double bal = pe.amounts.get(2);
                    double signedBal = "Dr".equalsIgnoreCase(pe.drCr) ? bal : -bal;
                    if (debit > 0) {
                        type = "gave";
                        txAmt = debit;
                    } else {
                        type = "got";
                        txAmt = credit;
                    }
                    prevBal = signedBal;
                } else if (pe.amounts.size() == 2) {
                    txAmt = pe.amounts.get(0);
                    double rawBal = pe.amounts.get(1);
                    double signedBal = "Dr".equalsIgnoreCase(pe.drCr) ? rawBal : -rawBal;
                    double diff = Math.round((signedBal - prevBal) * 100.0) / 100.0;

                    if (Math.abs(diff - txAmt) < 1.0) {
                        type = "gave";
                    } else if (Math.abs(diff - (-txAmt)) < 1.0) {
                        type = "got";
                    } else {
                        type = diff >= 0 ? "gave" : "got";
                    }
                    prevBal = signedBal;
                } else if (pe.amounts.size() == 1) {
                    txAmt = pe.amounts.get(0);
                    type = "gave";
                }

                long amtInPaise = Math.round(txAmt * 100.0);
                JSONObject entryJson = new JSONObject();
                entryJson.put("t", pe.timestamp);
                entryJson.put("amt", amtInPaise);
                entryJson.put("type", type);
                entryJson.put("note", pe.details);
                entriesArray.put(entryJson);
            }

            result.put("success", true);
            result.put("customerName", customerName);
            result.put("phone", phone);
            result.put("entries", entriesArray);

        } catch (Exception e) {
            e.printStackTrace();
            try {
                result.put("success", false);
                result.put("error", "Failed to parse PDF content: " + e.getLocalizedMessage());
            } catch (Exception ignored) {}
        }
        return result;
    }

    /**
     * Resolves the customer name from a statement's text.
     *
     * Each label is searched in its own pass, in priority order. A single
     * alternation would return the leftmost match in document order instead, so a
     * header such as "Name: Deva Stores" could beat a later "Customer: Raju".
     */
    private static String extractCustomerName(String pdfText) {
        for (String label : NAME_LABELS) {
            Matcher labelledMatcher = Pattern.compile(
                    "^\\s*" + label + "\\s*[:\\-]\\s*(.+)$",
                    Pattern.MULTILINE | Pattern.CASE_INSENSITIVE).matcher(pdfText);
            while (labelledMatcher.find()) {
                String candidate = cleanName(labelledMatcher.group(1));
                if (isValidName(candidate)) {
                    return candidate;
                }
            }
        }

        // "<name> Statement" heading, restricted to the document header so that
        // body copy mentioning the word "statement" cannot win.
        String[] lines = pdfText.split("\\r?\\n");
        int inspected = 0;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (++inspected > 6) break;

            Matcher headerMatcher = Pattern.compile("^(.*?)\\s+Statement\\b", Pattern.CASE_INSENSITIVE).matcher(trimmed);
            if (headerMatcher.find()) {
                String candidate = cleanName(headerMatcher.group(1));
                if (isValidName(candidate)) {
                    return candidate;
                }
            }
        }

        // Khatabook summaries end with "(<name> will give)" / "(<name> will get)".
        Matcher willMatcher = Pattern.compile("\\(?([A-Za-z][A-Za-z0-9 ._'&]{1,50}?)\\s+will\\s+(?:give|get)\\)?",
                Pattern.CASE_INSENSITIVE).matcher(pdfText);
        while (willMatcher.find()) {
            String candidate = cleanName(willMatcher.group(1));
            if (isValidName(candidate)) {
                return candidate;
            }
        }

        Matcher statementFor = Pattern.compile("Statement\\s+for\\s*[:\\-]?\\s*(.+)", Pattern.CASE_INSENSITIVE).matcher(pdfText);
        while (statementFor.find()) {
            String candidate = cleanName(statementFor.group(1));
            if (isValidName(candidate)) {
                return candidate;
            }
        }

        return "Imported Customer";
    }

    private static String cleanName(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim();
        cleaned = cleaned.replaceAll("^[\\s:,\u2013\u2014-]+", "");
        cleaned = cleaned.replaceAll("[\\s:,\u2013\u2014-]+$", "");
        return cleaned.replaceAll("\\s+", " ").trim();
    }

    private static boolean isValidName(String candidate) {
        if (candidate == null) return false;
        String value = candidate.trim();
        if (value.length() < 2 || value.length() > 60) return false;
        if (!value.matches(".*[A-Za-z].*")) return false;
        if (value.matches(".*\\d{4}.*")) return false;
        if (GENERIC_NAMES.contains(value.toLowerCase(Locale.ROOT))) return false;

        String lower = " " + value.toLowerCase(Locale.ROOT) + " ";
        for (String token : GENERIC_TOKENS) {
            if (lower.contains(" " + token + " ")) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSkipLine(String line) {
        String trimmed = line.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);

        // Carry-forward rows render as "21 March 2025 (Opening Balance: 0.00)".
        // Only the parenthesised summary form is dropped; a real transaction whose
        // note merely mentions the phrase must still be imported.
        Matcher carryForward = CARRY_FORWARD_ROW.matcher(lower);
        if (carryForward.find()) {
            return true;
        }

        // A line that begins with a date is a transaction row, even if its note
        // happens to contain words like "balance" or "statement". Never drop it.
        if (STARTS_WITH_DATE.matcher(trimmed).find()) {
            return false;
        }

        return lower.startsWith("opening balance")
                || lower.startsWith("closing balance")
                || lower.startsWith("net balance")
                || lower.startsWith("total")
                || lower.startsWith("page ")
                || lower.startsWith("khatabook")
                || lower.startsWith("report generated")
                || lower.startsWith("date ")
                || lower.startsWith("help:")
                || lower.startsWith("t&c")
                || lower.equals("debit(-)")
                || lower.equals("credit(+)")
                || lower.equals("balance")
                || lower.equals("statement");
    }

    private static class ParsedEntry {
        long timestamp;
        List<Double> amounts;
        String drCr;
        String details;
    }
}
