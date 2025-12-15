package com.meist;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class Main {

    public static final int PORT = 8080;

    public static void main(String[] args) {
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("Server in ascolto sulla porta " + PORT);

            // Ciclo infinito per accettare connessioni in arrivo
            while (true) {
                // Accetta una connessione in ingresso
                Socket socket = serverSocket.accept();

                // Gestisci ogni connessione in un nuovo thread
                new Thread(() -> SimpleHttpServer.handleRequest(socket)).start();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
