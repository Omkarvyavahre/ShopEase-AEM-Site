package com.nbc.ubd.caf.core.services.impl;

import com.day.cq.commons.Externalizer;
import com.day.cq.replication.ReplicationActionType;
import com.day.cq.replication.ReplicationException;
import com.day.cq.replication.Replicator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nbc.ubd.caf.core.config.AuthorConnectionConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.services.AEMDirectUploadService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.io.IOUtils;
import org.apache.http.HttpEntity;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.*;
import org.apache.http.entity.ByteArrayEntity;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.apache.sling.api.resource.ResourceResolver;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;

import javax.jcr.Session;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Iterator;

@Component(service = AEMDirectUploadService.class, immediate = true,
        property = {Constants.SERVICE_DESCRIPTION + "=CAF AEM Direct Upload Service"})
public class AEMDirectUploadServiceImpl implements AEMDirectUploadService {

    @Reference
    private transient AuthorConnectionConfig authorConnectionConfig;

    @Reference(cardinality = ReferenceCardinality.OPTIONAL)
    private Replicator replicator;

    @Reference
    private transient Externalizer externalizer;

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public String UploadAsset(InputStream is,
                              String damPathAndFileName,
                              boolean replicate,
                              Session jcrSession) throws IOException, ReplicationException {

        try (ResourceResolver serviceResourceResolver =
                     CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {

            final String authorBase = CAFUtils.TrimEnd(
                    externalizer.authorLink(serviceResourceResolver, "/"));

            final String basic = authorConnectionConfig.getAuthor_servlet_u() + ":" +
                    authorConnectionConfig.getAuthor_servlet_p();
            final String authHeaderPrefix = "Basic " +
                    Base64.getEncoder().encodeToString(basic.getBytes(StandardCharsets.UTF_8));

            RequestConfig reqConfig = RequestConfig.custom()
                    .setConnectTimeout(20000)
                    .setSocketTimeout(60000)
                    .build();

            try (CloseableHttpClient http = HttpClients.custom()
                    .setDefaultRequestConfig(reqConfig)
                    .build()) {

                // Normalize path
                String path = damPathAndFileName.replace("//", "/");
                if (!path.startsWith("/content/dam/")) {
                    throw new IllegalArgumentException("Path must start with /content/dam/");
                }
                int lastSlash = path.lastIndexOf('/');
                String folderPath = path.substring(0, lastSlash);
                String fileName = path.substring(lastSlash + 1);

                // Read stream
                byte[] bytes = IOUtils.toByteArray(is);
                long fileSize = bytes.length;

                // 1) INITIATE
                String initUrl = authorBase + folderPath + ".initiateUpload.json";
                String form = "fileName=" + url(fileName) + "&fileSize=" + fileSize;

                HttpPost initReq = new HttpPost(initUrl);
                initReq.setHeader("Authorization", authHeaderPrefix);
                initReq.setHeader("Content-Type", "application/x-www-form-urlencoded");
                initReq.setEntity(new StringEntity(form));

                try (CloseableHttpResponse initResp = http.execute(initReq)) {
                    ensure2xx(initResp, "Initiate upload failed");
                    String body = EntityUtils.toString(initResp.getEntity(), StandardCharsets.UTF_8);
                    JsonNode initJson = mapper.readTree(body);

                    JsonNode uploadUris = require(initJson, "uploadURIs");
                    String completeUri = require(initJson, "completeURI").asText();
                    String uploadToken = require(initJson, "uploadToken").asText();

                    long minPart = initJson.path("minPartSize").asLong(5 * 1024 * 1024L);
                    long maxPart = initJson.path("maxPartSize").asLong(100 * 1024 * 1024L);

                    if (uploadUris.isEmpty()) {
                        throw new IllegalStateException("No upload URIs returned");
                    }

                    // 2) UPLOAD
                    if (uploadUris.size() == 1) {
                        String putUrl = uploadUris.get(0).asText();
                        HttpPut putReq = new HttpPut(putUrl);
                        putReq.setEntity(new ByteArrayEntity(bytes));
                        try (CloseableHttpResponse putResp = http.execute(putReq)) {
                            ensure2xx(putResp, "Binary PUT failed");
                        }
                    } else {
                        long offset = 0;
                        Iterator<JsonNode> it = uploadUris.elements();
                        int index = 0;
                        while (it.hasNext()) {
                            String partUrl = it.next().asText();
                            long remaining = bytes.length - offset;
                            int thisPart = (int) Math.min(Math.max(minPart, 1), Math.min(maxPart, remaining));
                            byte[] chunk = new byte[thisPart];
                            System.arraycopy(bytes, (int) offset, chunk, 0, thisPart);

                            HttpPut partPut = new HttpPut(partUrl);
                            partPut.setEntity(new ByteArrayEntity(chunk));
                            try (CloseableHttpResponse partResp = http.execute(partPut)) {
                                ensure2xx(partResp, "Binary part PUT failed at index " + index);
                            }
                            offset += thisPart;
                            index++;
                        }
                    }

                    // 3) COMPLETE
                    String completeUrl = authorBase + completeUri;
                    String completeForm = "uploadToken=" + url(uploadToken) + "&fileName=" + url(fileName);

                    HttpPost completeReq = new HttpPost(completeUrl);
                    completeReq.setHeader("Authorization", authHeaderPrefix);
                    completeReq.setHeader("Content-Type", "application/x-www-form-urlencoded");
                    completeReq.setEntity(new StringEntity(completeForm));

                    try (CloseableHttpResponse completeResp = http.execute(completeReq)) {
                        ensure2xx(completeResp, "Complete upload failed");
                    }

                    // 4) Optional replicate
                    if (replicate && replicator != null && jcrSession != null && jcrSession.isLive()) {
                        replicator.replicate(jcrSession, ReplicationActionType.ACTIVATE, path);
                    }

                    return path;
                }
            }
        }
    }

    // Helpers

    private static void ensure2xx(CloseableHttpResponse resp, String msg) throws IOException {
        int code = resp.getStatusLine().getStatusCode();
        if (code < 200 || code >= 300) {
            HttpEntity entity = resp.getEntity();
            String body = entity != null ? EntityUtils.toString(entity, StandardCharsets.UTF_8) : "";
            throw new IllegalStateException(msg + " [status=" + code + "] " + body);
        }
    }

    private static JsonNode require(JsonNode node, String field) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) throw new IllegalStateException("Missing field: " + field);
        return v;
    }

    private static String url(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
