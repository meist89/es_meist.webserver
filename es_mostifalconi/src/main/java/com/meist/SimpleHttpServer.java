package com.meist;

import java.io.*;
import java.net.*;
import java.util.*;

public class SimpleHttpServer {
    public static final int PORT = 8080;
    public static final String DOC_ROOT = "htdocs";  

    public static void main(String[] args) {
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("Server in ascolto sulla porta " + PORT);

            while (true) {
                // Accetta una connessione
                Socket socket = serverSocket.accept();

                // Gestisci la connessione in un thread separato
                new Thread(() -> handleRequest(socket)).start();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    static void handleRequest(Socket socket) {
        try (
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
            DataOutputStream outBinary = new DataOutputStream(socket.getOutputStream())
        ) {
            String line = in.readLine();  // Leggi la prima riga della richiesta
            if (line == null || !line.matches("^[A-Z]+ /.* HTTP/1.1$")) {
                sendError(out, 400, "Bad Request");
                return;
            }

            // Estrapola metodo, risorsa e versione
            String[] parts = line.split(" ");
            String method = parts[0];
            String path = parts[1];
            String version = parts[2];

            // Sanifica il percorso per evitare path traversal
            path = sanitizePath(path);

            // Inizializza Content-Length
            int contentLength = 0;

            // Leggi gli header fino a una riga vuota
            String header;
            while ((header = in.readLine()) != null && !header.isEmpty()) {
                if (header.startsWith("Content-Length:")) {
                    contentLength = Integer.parseInt(header.split(":")[1].trim());
                }
            }

            // Gestisci il metodo
            switch (method) {
                case "GET":
                    handleGet(path, out, outBinary);
                    break;
                case "HEAD":
                    handleHead(path, out);
                    break;
                case "POST":
                    handlePost(in, contentLength, out);
                    break;
                default:
                    sendError(out, 405, "Method Not Allowed");
                    break;
            }

            logRequest(socket.getInetAddress().getHostAddress(), method, path, 200, "-", "0");
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            try {
                socket.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    // Funzione per sanificare il percorso
    private static String sanitizePath(String path) {
        if (path.contains("..")) {
            return "/";  // Impedisce il path traversal
        }
        return path;
    }

    // Funzione per gestire la richiesta GET
    private static void handleGet(String path, PrintWriter out, DataOutputStream outBinary) throws IOException {
        if (path.endsWith("/")) {
            path += "index.html";  // Aggiunge index.html se il percorso termina con "/"
        }

        File file = new File(DOC_ROOT, path);
        if (file.exists() && file.isFile()) {
            sendFile(file, outBinary);
            sendResponse(out, 200, "OK", getContentType(file), file.length());
        } else {
            File notFoundFile = new File(DOC_ROOT, "404.html");
            if (notFoundFile.exists()) {
                sendFile(notFoundFile, outBinary);
                sendResponse(out, 404, "Not Found", "text/html", notFoundFile.length());
            } else {
                sendError(out, 404, "Not Found");
            }
        }
    }

    // Funzione per gestire la richiesta HEAD
    private static void handleHead(String path, PrintWriter out) throws IOException {
        if (path.endsWith("/")) {
            path += "index.html";  // Aggiunge index.html se il percorso termina con "/"
        }

        File file = new File(DOC_ROOT, path);
        if (file.exists() && file.isFile()) {
            sendResponse(out, 200, "OK", getContentType(file), file.length());
        } else {
            sendError(out, 404, "Not Found");
        }
    }

    // Funzione per gestire la richiesta POST
    private static void handlePost(BufferedReader in, int contentLength, PrintWriter out) throws IOException {
        String body = readBody(in, contentLength);
        sendResponse(out, 200, "OK", "text/html", 0);
        out.println("<html><body><h1>Post Body</h1><p>" + body + "</p></body></html>");
    }

    // Funzione per inviare una risposta HTTP con il corpo
    private static void sendResponse(PrintWriter out, int statusCode, String statusMessage, String contentType, long contentLength) {
        out.println("HTTP/1.1 " + statusCode + " " + statusMessage);
        out.println("Content-Type: " + contentType);
        out.println("Content-Length: " + contentLength);
        out.println();  // Linea vuota tra header e body
    }

    // Funzione per inviare un errore HTTP
    private static void sendError(PrintWriter out, int statusCode, String statusMessage) {
        sendResponse(out, statusCode, statusMessage, "text/html", 0);
        out.println("<html><body><h1>" + statusMessage + "</h1></body></html>");
    }

    // Funzione per inviare un file binario al client
    private static void sendFile(File file, DataOutputStream outBinary) throws IOException {
        try (InputStream input = new FileInputStream(file)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = input.read(buf)) != -1) {
                outBinary.write(buf, 0, n);
            }
        }
    }

    // Funzione per determinare il Content-Type in base all'estensione del file
    private static String getContentType(File file) {
        String ext = getFileExtension(file);
        switch (ext) {
            case "html":
                return "text/html";
            case "css":
                return "text/css";
            case "js":
                return "application/javascript";
            case "png":
                return "image/png";
            case "jpg":
            case "jpeg":
                return "image/jpeg";
            case "gif":
                return "image/gif";
            default:
                return "application/octet-stream";  // Default per file binari
        }
    }

    // Funzione per ottenere l'estensione del file
    private static String getFileExtension(File file) {
        String filename = file.getName();
        int dotIndex = filename.lastIndexOf('.');
        return (dotIndex == -1) ? "" : filename.substring(dotIndex + 1).toLowerCase();
    }

    // Funzione per leggere il corpo di una richiesta POST
    private static String readBody(BufferedReader in, int contentLength) throws IOException {
        if (contentLength <= 0) {
            return "";
        }
        char[] buf = new char[contentLength];
        int read = 0;
        while (read < contentLength) {
            int n = in.read(buf, read, contentLength - read);
            if (n == -1) {
                break;
            }
            read += n;
        }
        return new String(buf, 0, read);
    }

    // Funzione per registrare la richiesta nei log
    private static void logRequest(String ip, String method, String path, int status, String userAgent, String bytesSent) {
        try (PrintWriter log = new PrintWriter(new FileWriter("server.log", true))) {
            log.printf("%s - %s %s %d %s %s%n", ip, method, path, status, userAgent, bytesSent);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
