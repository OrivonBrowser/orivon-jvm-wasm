import org.apache.avro.*;
import org.apache.avro.generic.*;
import org.apache.avro.file.*;
import java.io.File;
public class Main {
    public static void main(String[] a) throws Exception {
        Schema s = new Schema.Parser().parse("{\"type\":\"record\",\"name\":\"R\",\"fields\":[{\"name\":\"id\",\"type\":\"int\"},{\"name\":\"s\",\"type\":[\"null\",\"string\"]},{\"name\":\"l\",\"type\":{\"type\":\"array\",\"items\":\"long\"}}]}");
        for (String codec : new String[] {"null", "deflate", "bzip2", "snappy", "zstandard"}) {
            try {
                var w = new DataFileWriter<GenericRecord>(new GenericDatumWriter<>(s));
                w.setCodec(CodecFactory.fromString(codec));
                w.create(s, new File(codec + ".avro"));
                for (int i = 0; i < 10000; i++) { var r = new GenericData.Record(s); r.put("id", i); r.put("s", i % 3 == 0 ? null : "v" + i); r.put("l", java.util.List.of((long) i, (long) i * 1000000007L)); w.append(r); }
                w.close();
                long sum = 0; int n = 0;
                try (var rd = new DataFileReader<GenericRecord>(new File(codec + ".avro"), new GenericDatumReader<>())) { for (var r : rd) { sum += (Integer) r.get("id"); n++; } }
                System.out.println(codec + " " + n + " " + sum);
            } catch (Throwable t) { while (t.getCause() != null) t = t.getCause(); System.out.println(codec + ": " + t.getClass().getSimpleName()); }
        }
    }
}
