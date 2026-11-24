import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

public class Main {
    static String quote(String s) { return "\"" + s.replace("\\","\\\\").replace("\"","\\\"") + "\""; }
    static String array(List<String> items) { return "[" + String.join(",",items) + "]"; }
    static String queue(List<Studio.Job> jobs) {
        return array(jobs.stream().map(j -> quote("№"+j.id()+" · "+Studio.TYPES[j.type()]+(j.repair()?" · исправление":""))).toList());
    }
    static String crews(List<Studio.Crew> crews,int tick) {
        return array(crews.stream().map(c -> array(List.of(quote(c.name), quote(c.job == null ? "" : "№"+c.job.id()+" · "+c.operation),
            String.valueOf(c.job == null ? 0 : (c.end-tick)/2.0)))).toList());
    }
    static String moves(Studio s) {
        return array(s.moves.stream().map(m -> array(List.of(
            String.valueOf(m.job()), quote(m.from()), quote(m.to())))).toList());
    }
    static String snapshot(Studio s) {
        return "{\"time\":"+s.tick/2.0+",\"q1\":"+queue(s.q1)+",\"q2\":"+queue(s.q2)+",\"prep\":"+crews(s.prep,s.tick)
            +",\"film\":"+crews(s.film,s.tick)+",\"arrived\":"+s.arrived+",\"ready\":"+s.ready+",\"faults\":"+s.faults
            +",\"temp\":"+ratio(s.temporary,s.prepared)+",\"fast\":"+ratio(s.fast,s.shoots)+",\"wait\":"+ratio(s.waitTicks,s.visits)/2
            +",\"moves\":"+moves(s)+",\"events\":"+array(s.events.stream().map(Main::quote).toList())+"}";
    }
    static double ratio(long n,int d) { return d == 0 ? 0 : (double)n/d; }
    static String crewStates(List<Studio.Crew> crews) {
        return crews.stream().map(c -> c.name+" "+(c.job==null?"свободна":"№"+c.job.id()+" "+c.operation)).collect(Collectors.joining(" | "));
    }
    static void send(HttpExchange x,String type,byte[] data) throws java.io.IOException {
        x.getResponseHeaders().set("Content-Type",type+"; charset=utf-8");
        x.sendResponseHeaders(200,data.length);
        try(var out=x.getResponseBody()){out.write(data);}
    }
    public static void main(String[] args) throws Exception {
        Studio s = new Studio();
        var frames = new ArrayList<String>();
        var csv = new StringBuilder("\uFEFFВремя (ч);Q1;Q2;Инвентарные группы;Съёмочные группы;Поступило;Готово;Возвраты;События\r\n");
        for (;;) {
            frames.add(snapshot(s));
            csv.append(s.tick/2.0+";"+s.q1.size()+";"+s.q2.size()+";"+crewStates(s.prep)+";"+crewStates(s.film)+";"+s.arrived+";"+s.ready+";"+s.faults+";"+String.join(" | ",s.events)+"\r\n");
            if(s.tick==Studio.END) break;
            s.step();
        }
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",args.length==0?8080:Integer.parseInt(args[0])),0);
        server.createContext("/api/run", x -> send(x,"application/json",array(frames).getBytes(StandardCharsets.UTF_8)));
        server.createContext("/protocol.csv", x -> send(x,"text/csv",csv.toString().getBytes(StandardCharsets.UTF_8)));
        server.createContext("/", x -> {
            String path=x.getRequestURI().getPath();
            String type=switch(path){case "/" -> "text/html"; case "/app.js" -> "text/javascript"; case "/style.css" -> "text/css"; default -> null;};
            if(type==null){x.sendResponseHeaders(404,-1);x.close();return;}
            send(x,type,Files.readAllBytes(Path.of("web",path.equals("/")?"index.html":path.substring(1))));
        });
        server.start();
        System.out.println("Киностудия · http://127.0.0.1:"+server.getAddress().getPort());
    }
}
