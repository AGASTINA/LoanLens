package com.newgen.los.web;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoanLensHttpServerTest {
    @Test
    void servesLoanLensAssetsOnLoopback() throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        }
        LoanLensHttpServer server = new LoanLensHttpServer(
                new LoanLensHttpServer.Services(null, null, null, null, null, null, null, null, null, null, null),
                port);
        try {
            server.start();
            HttpClient client = HttpClient.newHttpClient();
            HttpResponse<String> index = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            HttpResponse<String> script = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/assets/app.js")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());

            assertEquals(200, index.statusCode());
            assertTrue(index.body().contains("LoanLens"));
            assertEquals(200, script.statusCode());
            assertTrue(script.body().contains("/api/dashboard"));
        } finally {
            server.close();
        }
    }
}
