package ru.studio;

import ru.studio.service.SimulationService;
import ru.studio.web.SimulationController;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;

/** Точка входа. Расчёт и HTTP-обработчики вынесены в отдельные классы. */
public class Main {
    public static void main(String[] args) throws Exception {
        int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        new SimulationController(new SimulationService()).register(server);
        server.start();
        System.out.println("Киностудия · http://127.0.0.1:" + port);
    }
}
