import org.apache.kafka.clients.producer.*;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.common.Uuid;
import java.util.*;
import java.time.Duration;
import java.nio.file.*;
public class Main {
    public static void main(String[] args) throws Exception {
        var conf = new Properties();
        conf.put("process.roles", "broker,controller"); conf.put("node.id", "1");
        conf.put("controller.quorum.voters", "1@127.0.0.1:19093");
        conf.put("listeners", "PLAINTEXT://127.0.0.1:19092,CONTROLLER://127.0.0.1:19093");
        conf.put("advertised.listeners", "PLAINTEXT://127.0.0.1:19092");
        conf.put("controller.listener.names", "CONTROLLER");
        conf.put("listener.security.protocol.map", "CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT");
        conf.put("log.dirs", Path.of("klogs").toAbsolutePath().toString());
        conf.put("offsets.topic.replication.factor", "1"); conf.put("offsets.topic.num.partitions", "1");
        conf.put("log.index.size.max.bytes", "1048576"); conf.put("num.network.threads", "1"); conf.put("num.io.threads", "2"); conf.put("background.threads", "2");
        try (var w = Files.newBufferedWriter(Path.of("server.properties"))) { conf.store(w, null); }
        kafka.tools.StorageTool.execute(new String[] {"format", "-t", Uuid.randomUuid().toString(), "-c", "server.properties"}, System.err);
        var server = new kafka.server.KafkaRaftServer(kafka.server.KafkaConfig.fromProps(conf, false), org.apache.kafka.common.utils.Time.SYSTEM);
        server.startup();
        var p = new Properties(); p.put("bootstrap.servers", "127.0.0.1:19092"); p.put("key.serializer", "org.apache.kafka.common.serialization.StringSerializer"); p.put("value.serializer", "org.apache.kafka.common.serialization.StringSerializer");
        p.put("key.deserializer", "org.apache.kafka.common.serialization.StringDeserializer"); p.put("value.deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        try (var admin = Admin.create(p)) { admin.createTopics(List.of(new NewTopic("t", 2, (short) 1))).all().get(); }
        try (var pr = new KafkaProducer<String, String>(p)) { for (int i = 0; i < 1000; i++) pr.send(new ProducerRecord<>("t", "k" + i % 10, "v" + i)); pr.flush(); }
        p.put("group.id", "g"); p.put("auto.offset.reset", "earliest");
        try (var c = new KafkaConsumer<String, String>(p)) {
            c.subscribe(List.of("t")); int n = 0; long sum = 0; long end = System.currentTimeMillis() + 120000;
            while (n < 1000 && System.currentTimeMillis() < end) for (var r : c.poll(Duration.ofMillis(200))) { n++; sum += Integer.parseInt(r.value().substring(1)); }
            System.out.println(n + " " + sum);
        }
        server.shutdown(); server.awaitShutdown();
        System.exit(0);
    }
}
