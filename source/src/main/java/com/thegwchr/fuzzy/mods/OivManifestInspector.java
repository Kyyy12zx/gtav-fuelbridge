package com.thegwchr.fuzzy.mods;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** Read-only, bounded inspection of an OIV assembly.xml manifest. */
public final class OivManifestInspector {
    public static final int MAX_MANIFEST_BYTES = 1024 * 1024;

    public static final class Summary {
        public final String manifestPath;
        public final String packageName;
        public final int addOperations;
        public final int replaceOperations;
        public final int deleteOperations;
        public final int otherElements;
        public final boolean hasArchiveOperations;

        private Summary(String path, String name, int add, int replace, int delete, int other) {
            manifestPath = path;
            packageName = name;
            addOperations = add;
            replaceOperations = replace;
            deleteOperations = delete;
            otherElements = other;
            hasArchiveOperations = add + replace + delete > 0;
        }
    }

    private OivManifestInspector() {}

    public static Summary inspect(File oiv) throws IOException {
        if (ModInputFormat.detect(oiv) != ModInputFormat.Type.OIV) {
            throw new IOException("Selected file is not a recognized OIV package");
        }
        try (ZipFile zip = new ZipFile(oiv)) {
            ZipEntry manifest = null;
            String manifestPath = null;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                if ("assembly.xml".equals(entry.getName().toLowerCase(Locale.ROOT))
                        || entry.getName().toLowerCase(Locale.ROOT).endsWith("/assembly.xml")) {
                    if (manifest != null) throw new IOException("OIV contains multiple assembly.xml manifests");
                    manifest = entry;
                    manifestPath = entry.getName();
                }
            }
            if (manifest == null) throw new IOException("OIV assembly.xml is missing");
            if (manifest.getSize() > MAX_MANIFEST_BYTES) throw new IOException("OIV manifest is too large");
            byte[] xml;
            try (java.io.InputStream input = zip.getInputStream(manifest);
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (output.size() + read > MAX_MANIFEST_BYTES) throw new IOException("OIV manifest is too large");
                    output.write(buffer, 0, read);
                }
                xml = output.toByteArray();
            }
            return parse(xml, manifestPath);
        }
    }

    private static Summary parse(byte[] xml, String path) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            try { factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, ""); } catch (IllegalArgumentException ignored) {}
            try { factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, ""); } catch (IllegalArgumentException ignored) {}
            Document document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            Element root = document.getDocumentElement();
            String name = firstText(root, "name");
            int add = count(root, "add");
            int replace = count(root, "replace");
            int delete = count(root, "delete");
            int other = count(root, "archive") + count(root, "package");
            return new Summary(path, name, add, replace, delete, other);
        } catch (Exception failure) {
            if (failure instanceof IOException) throw (IOException) failure;
            throw new IOException("OIV manifest is invalid or uses unsupported XML features", failure);
        }
    }

    private static int count(Element root, String tag) {
        NodeList nodes = root.getElementsByTagName(tag);
        return nodes.getLength();
    }

    private static String firstText(Element root, String tag) {
        NodeList nodes = root.getElementsByTagName(tag);
        if (nodes.getLength() == 0) return null;
        String value = nodes.item(0).getTextContent();
        return value == null ? null : value.trim();
    }
}
