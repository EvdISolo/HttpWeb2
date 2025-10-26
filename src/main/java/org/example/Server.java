package org.example;



import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.net.URI;
import org.apache.http.client.utils.URLEncodedUtils;
import org.apache.http.NameValuePair;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;

public class Server {
    final List<String> validPaths = List.of(
            "/index.html", "/spring.svg", "/spring.png", "/resources.html",
            "/styles.css", "/app.js", "/links.html", "/forms.html",
            "/classic.html", "/events.html", "/events.js"
    );
    ExecutorService executorService;

    public Server(int numberOfThreads) {
        executorService = Executors.newFixedThreadPool(numberOfThreads);
    }

    public void start(int port) {
        try (final var serverSocket = new ServerSocket(port)) {
            while (true) {
                final var socket = serverSocket.accept();
                executorService.execute(() -> connectionProcessing(socket));
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void connectionProcessing(Socket socket) {
        try (
                final var in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                final var out = new BufferedOutputStream(socket.getOutputStream())
        ) {
            final var requestLine = in.readLine();
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }

            // Создаем объект Request для парсинга строки
            Request request = new Request(requestLine);
            String path = request.getPath();

            if (!validPaths.contains(path)) {
                out.write((
                        "HTTP/1.1 404 Not Found\r\n" +
                                "Content-Length: 0\r\n" +
                                "Connection: close\r\n" +
                                "\r\n"
                ).getBytes());
                out.flush();
                return;
            }

            final var filePath = Path.of(".", "public", path);
            final var mimeType = Files.probeContentType(filePath);
            if (path.equals("/classic.html")) {
                final var template = Files.readString(filePath);
                final var content = template.replace(
                        "{time}",
                        LocalDateTime.now().toString()
                ).getBytes();
                out.write((
                        "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: " + mimeType + "\r\n" +
                                "Content-Length: " + content.length + "\r\n" +
                                "Connection: close\r\n" +
                                "\r\n"
                ).getBytes());
                out.write(content);
                out.flush();
                return;
            }

            // Пример использования query-параметра 'last'
            String lastParam = request.getQueryParam("last");
            if (lastParam != null) {
                try {
                    int lastValue = Integer.parseInt(lastParam);
                    // Можно использовать lastValue по необходимости
                    System.out.println("Параметр last: " + lastValue);
                } catch (NumberFormatException e) {
                    // Обработка некорректного числа
                }
            }

            final var length = Files.size(filePath);
            out.write((
                    "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: " + mimeType + "\r\n" +
                            "Content-Length: " + length + "\r\n" +
                            "Connection: close\r\n" +
                            "\r\n"
            ).getBytes());
            Files.copy(filePath, out);
            out.flush();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // Внутренний класс для парсинга строки запроса и получения параметров
    private static class Request {
        private String method;
        private String path; // без query
        private Map<String, List<String>> queryParams = new HashMap<>();

        public Request(String requestLine) {
            String[] parts = requestLine.split(" ");
            if (parts.length != 3) {
                throw new IllegalArgumentException("Invalid request line");
            }
            this.method = parts[0];
            String url = parts[1];

            int qIndex = url.indexOf("?");
            if (qIndex >= 0) {
                this.path = url.substring(0, qIndex);
                String queryString = url.substring(qIndex + 1);
                parseQueryParams(queryString);
            } else {
                this.path = url;
            }
        }

        private void parseQueryParams(String queryString) {
            List<NameValuePair> params = URLEncodedUtils.parse(URI.create("http://localhost/?" + queryString), StandardCharsets.UTF_8);
            for (NameValuePair param : params) {
                queryParams.computeIfAbsent(param.getName(), k -> new ArrayList<>()).add(param.getValue());
            }
        }

        public String getPath() {
            return path;
        }

        public String getQueryParam(String name) {
            List<String> values = queryParams.get(name);
            if (values == null || values.isEmpty()) return null;
            return values.get(0);
        }
    }
}

