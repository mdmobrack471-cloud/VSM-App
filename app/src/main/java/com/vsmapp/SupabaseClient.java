package com.vsmapp;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class SupabaseClient {
    private static final String VOTER_COLUMNS =
            "id,serial_no,voter_name,father_name,mother_name,address,uploaded_by,created_at";
    private final String baseUrl;
    private final String publishableKey;

    SupabaseClient(String baseUrl, String publishableKey) {
        if (baseUrl == null || baseUrl.trim().isEmpty()
                || publishableKey == null || publishableKey.trim().isEmpty()) {
            throw new IllegalStateException("Supabase URL and publishable key are not configured.");
        }
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.publishableKey = publishableKey;
    }

    List<Voter> search(String term, String firebaseToken) throws IOException, JSONException {
        String query = "select=" + encode(VOTER_COLUMNS) + "&order=serial_no.asc&limit=100";
        if (term != null && !term.trim().isEmpty()) {
            String normalized = VoterImportParser.normalizeDigits(term.trim());
            String pattern = "\"*" + normalized.replace("\\", "\\\\")
                    .replace("\"", "\\\"").replace(",", "\\,") + "*\"";
            String filter = "or=(voter_name.ilike." + pattern
                    + ",father_name.ilike." + pattern
                    + ",mother_name.ilike." + pattern
                    + ",address.ilike." + pattern;
            if (normalized.matches("[0-9]+")) {
                filter += ",serial_no.eq." + normalized;
            }
            filter += ")";
            query += "&" + encode(filter);
        }
        JSONArray response = new JSONArray(request(
                "GET", "/rest/v1/voters?" + query, firebaseToken, null, "application/json"));
        List<Voter> voters = new ArrayList<>();
        for (int i = 0; i < response.length(); i++) {
            voters.add(Voter.fromJson(response.getJSONObject(i)));
        }
        return voters;
    }

    JSONArray backupVoters(String firebaseToken) throws IOException, JSONException {
        JSONArray allRows = new JSONArray();
        int offset = 0;
        final int pageSize = 500;
        while (true) {
            String query = "select=" + encode(VOTER_COLUMNS)
                    + "&order=serial_no.asc&limit=" + pageSize + "&offset=" + offset;
            JSONArray page = new JSONArray(request(
                    "GET", "/rest/v1/voters?" + query, firebaseToken, null, "application/json"));
            for (int i = 0; i < page.length(); i++) {
                allRows.put(page.getJSONObject(i));
            }
            if (page.length() < pageSize) {
                return allRows;
            }
            offset += pageSize;
        }
    }

    void importVoters(List<Voter> voters, String firebaseToken) throws IOException, JSONException {
        JSONArray rows = new JSONArray();
        for (Voter voter : voters) {
            rows.put(voter.toJson());
        }
        request("POST", "/rest/v1/voters", firebaseToken, rows.toString(), "application/json");
    }

    void uploadPdf(String userId, String filename, byte[] pdf, String firebaseToken) throws IOException {
        uploadFile("vsm-app-pdf-imports", userId, filename, pdf, "application/pdf", firebaseToken);
    }

    void uploadBackup(String userId, String filename, byte[] backup, String firebaseToken)
            throws IOException {
        uploadFile("vsm-app-voter-backups", userId, filename, backup, "application/json", firebaseToken);
    }

    private void uploadFile(String bucket, String userId, String filename, byte[] file,
                            String contentType, String firebaseToken) throws IOException {
        String path = encodePath(userId) + "/" + encodePath(filename);
        request("POST", "/storage/v1/object/" + bucket + "/" + path, firebaseToken,
                file, contentType);
    }

    private byte[] request(String method, String path, String token, String body, String contentType)
            throws IOException {
        return request(method, path, token,
                body == null ? null : body.getBytes(StandardCharsets.UTF_8), contentType);
    }

    private byte[] request(String method, String path, String token, byte[] body, String contentType)
            throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(20000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("apikey", publishableKey);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("Content-Type", contentType);
        if ("POST".equals(method) && path.startsWith("/rest/v1/")) {
            connection.setRequestProperty("Prefer", "return=minimal");
        }
        if (body != null) {
            connection.setDoOutput(true);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
        }

        int status = connection.getResponseCode();
        InputStream stream = status >= 200 && status < 300
                ? connection.getInputStream() : connection.getErrorStream();
        byte[] response = readAll(stream);
        connection.disconnect();
        if (status < 200 || status >= 300) {
            String message = new String(response, StandardCharsets.UTF_8);
            throw new IOException("Supabase request failed (" + status + "): " + message);
        }
        return response;
    }

    private static byte[] readAll(InputStream input) throws IOException {
        if (input == null) {
            return new byte[0];
        }
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private static String encode(String value) throws IOException {
        return URLEncoder.encode(value, "UTF-8");
    }

    private static String encodePath(String value) throws IOException {
        return encode(value).replace("+", "%20");
    }
}
