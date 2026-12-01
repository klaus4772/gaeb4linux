package com.example.gaebviewer.application.gaeb;

import org.w3c.dom.Element;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import java.io.ByteArrayInputStream;
import java.net.URL;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class GaebXmlSchemaValidator {

    private static final String SCHEMA_RESOURCE = "/xsd/GAEB_DA_XML_%s_3.3_2021-05.xsd";
    private static final ConcurrentMap<GaebSchemaVersion, Schema> SCHEMAS = new ConcurrentHashMap<>();

    public void validate(byte[] xml, GaebSchemaVersion expectedVersion) {
        if (xml == null || xml.length == 0) {
            throw new IllegalArgumentException("Das GAEB-Dokument ist leer.");
        }
        if (expectedVersion == null || expectedVersion == GaebSchemaVersion.UNKNOWN) {
            throw new IllegalArgumentException("Für das GAEB-Dokument ist keine unterstützte DA-Phase angegeben.");
        }

        try {
            Element root = GaebXmlSchemaValidator.parseRoot(xml);
            GaebSchemaVersion actualVersion = GaebSchemaVersion.fromString(root.getNamespaceURI());
            if (actualVersion != expectedVersion) {
                throw new IllegalArgumentException("Das GAEB-Dokument verwendet den Namespace '"
                        + root.getNamespaceURI() + "' (" + actualVersion + "), erwartet wird " + expectedVersion + ".");
            }

            var source = new StreamSource(new ByteArrayInputStream(xml));
            source.setSystemId("memory:/gaeb-export.xml");
            schema(expectedVersion).newValidator().validate(source);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Das GAEB-Dokument ist nicht XSD-konform ("
                    + expectedVersion + "): " + e.getMessage(), e);
        }
    }

    private Schema schema(GaebSchemaVersion version) throws Exception {
        Schema cached = SCHEMAS.get(version);
        if (cached != null) {
            return cached;
        }

        String resource = SCHEMA_RESOURCE.formatted(version.getDaNumber());
        URL schemaUrl = GaebXmlSchemaValidator.class.getResource(resource);
        if (schemaUrl == null) {
            throw new IllegalStateException("GAEB-XSD nicht gefunden: " + resource);
        }
        SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "file,jar");
        Schema compiled = factory.newSchema(schemaUrl);
        Schema previous = SCHEMAS.putIfAbsent(version, compiled);
        return previous == null ? compiled : previous;
    }

    private static Element parseRoot(byte[] xml) throws Exception {
        var factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml))
                .getDocumentElement();
    }
}
