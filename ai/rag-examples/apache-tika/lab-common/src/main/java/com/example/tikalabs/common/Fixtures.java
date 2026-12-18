package com.example.tikalabs.common;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Builds every sample document in memory, so no lab needs files from elsewhere. */
public final class Fixtures {

    private Fixtures() {
    }

    public static byte[] text(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] html() {
        return text("""
                <!DOCTYPE html>
                <html>
                  <head><title>Tika Field Notes</title><meta name="author" content="Ada"></head>
                  <body>
                    <h1>Release plan</h1>
                    <p>Ship the <b>parser</b> first.</p>
                    <ul><li>detect</li><li>parse</li></ul>
                    <table><tr><th>Lab</th><th>Topic</th></tr><tr><td>1</td><td>Handlers</td></tr></table>
                  </body>
                </html>
                """);
    }

    /**
     * A Word document with a heading, a table, core properties and one custom property.
     * Written as raw OOXML because Tika excludes poi-ooxml-lite, the schema classes POI
     * needs to create Word files. Reading them does not need those classes.
     */
    public static byte[] docx() throws IOException {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
        String officeDoc = "http://schemas.openxmlformats.org/officeDocument/2006";
        String pkg = "http://schemas.openxmlformats.org/package/2006";
        String word = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

        Map<String, byte[]> parts = new LinkedHashMap<>();
        parts.put("[Content_Types].xml", text(xml + """
                <Types xmlns="%s/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
                  <Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>
                  <Override PartName="/docProps/custom.xml" ContentType="application/vnd.openxmlformats-officedocument.custom-properties+xml"/>
                </Types>""".formatted(pkg)));
        parts.put("_rels/.rels", text(xml + """
                <Relationships xmlns="%1$s/relationships">
                  <Relationship Id="rId1" Type="%2$s/relationships/officeDocument" Target="word/document.xml"/>
                  <Relationship Id="rId2" Type="%1$s/relationships/metadata/core-properties" Target="docProps/core.xml"/>
                  <Relationship Id="rId3" Type="%2$s/relationships/custom-properties" Target="docProps/custom.xml"/>
                </Relationships>""".formatted(pkg, officeDoc)));
        parts.put("word/_rels/document.xml.rels", text(xml + """
                <Relationships xmlns="%s/relationships">
                  <Relationship Id="rId1" Type="%s/relationships/styles" Target="styles.xml"/>
                </Relationships>""".formatted(pkg, officeDoc)));
        parts.put("word/styles.xml", text(xml + """
                <w:styles xmlns:w="%s">
                  <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/></w:style>
                </w:styles>""".formatted(word)));
        parts.put("word/document.xml", text(xml + """
                <w:document xmlns:w="%s"><w:body>
                  <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Summary</w:t></w:r></w:p>
                  <w:p><w:r><w:t>Revenue grew in every region.</w:t></w:r></w:p>
                  <w:tbl><w:tr>
                    <w:tc><w:p><w:r><w:t>EMEA</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>42</w:t></w:r></w:p></w:tc>
                  </w:tr></w:tbl>
                </w:body></w:document>""".formatted(word)));
        parts.put("docProps/core.xml", text(xml + """
                <cp:coreProperties xmlns:cp="%s/metadata/core-properties"
                    xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcterms="http://purl.org/dc/terms/"
                    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
                  <dc:title>Quarterly Report</dc:title>
                  <dc:creator>Ada Lovelace</dc:creator>
                  <dcterms:created xsi:type="dcterms:W3CDTF">2026-01-15T10:00:00Z</dcterms:created>
                </cp:coreProperties>""".formatted(pkg)));
        parts.put("docProps/custom.xml", text(xml + """
                <Properties xmlns="%1$s/custom-properties" xmlns:vt="%1$s/docPropsVTypes">
                  <property fmtid="{D5CDD505-2E9C-101B-9397-08002B2CF9AE}" pid="2" name="Reviewer"><vt:lpwstr>Grace Hopper</vt:lpwstr></property>
                </Properties>""".formatted(officeDoc)));
        return zip(parts);
    }

    /** One PDF page per argument. */
    public static byte[] pdf(String... pages) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDDocumentInformation info = doc.getDocumentInformation();
            info.setTitle("Sample PDF");
            info.setAuthor("Alan Turing");
            for (String text : pages) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    content.newLineAtOffset(72, 700);
                    content.showText(text);
                    content.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    /** The right magic bytes and nothing else. */
    public static byte[] corruptPdf() {
        return text("%PDF-1.7\nnothing after this line is a PDF object\n");
    }

    /** Entries are written in the map's iteration order; pass a LinkedHashMap when order matters. */
    public static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    /** leaf.txt wrapped in {@code depth} layers of zip. */
    public static byte[] nestedZip(int depth) throws IOException {
        byte[] current = zip(Map.of("leaf.txt", text("bottom of the well")));
        for (int i = 1; i < depth; i++) {
            current = zip(Map.of("level" + i + ".zip", current));
        }
        return current;
    }

    /** An RFC 822 message with a plain-text body and one base64 attachment. */
    public static byte[] email(String attachmentName, byte[] attachment) {
        String encoded = Base64.getMimeEncoder().encodeToString(attachment);
        return text(String.join("\r\n",
                "From: Ada <ada@example.com>",
                "To: Grace <grace@example.com>",
                "Subject: Quarterly numbers",
                "Date: Mon, 02 Nov 2026 09:00:00 +0000",
                "MIME-Version: 1.0",
                "Content-Type: multipart/mixed; boundary=\"frontier\"",
                "",
                "--frontier",
                "Content-Type: text/plain; charset=UTF-8",
                "",
                "The report is attached.",
                "--frontier",
                "Content-Type: application/octet-stream",
                "Content-Transfer-Encoding: base64",
                "Content-Disposition: attachment; filename=\"" + attachmentName + "\"",
                "",
                encoded,
                "--frontier--",
                ""));
    }

    /** {@code size} identical characters, gzipped: tiny on disk, large once parsed. */
    public static byte[] gzipBomb(int size) throws IOException {
        byte[] filler = new byte[size];
        Arrays.fill(filler, (byte) 'a');
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(filler);
        }
        return out.toByteArray();
    }

    /** Keeps only the first half, as an interrupted upload would. */
    public static byte[] truncated(byte[] document) {
        return Arrays.copyOf(document, document.length / 2);
    }
}
