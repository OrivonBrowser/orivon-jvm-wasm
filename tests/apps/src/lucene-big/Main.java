import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.*;
import org.apache.lucene.index.*;
import org.apache.lucene.search.*;
import org.apache.lucene.queryparser.classic.QueryParser;
import org.apache.lucene.store.*;
public class Main {
    public static void main(String[] a) throws Exception {
        String[] words = "alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi omicron pi".split(" ");
        var r = new java.util.Random(7);
        try (Directory dir = FSDirectory.open(java.nio.file.Path.of("idx")); var an = new StandardAnalyzer()) {
            var cfg = new IndexWriterConfig(an).setRAMBufferSizeMB(4);
            try (var w = new IndexWriter(dir, cfg)) {
                for (int i = 0; i < 20000; i++) {
                    var d = new Document(); var b = new StringBuilder();
                    for (int k = 0; k < 40; k++) b.append(words[r.nextInt(words.length)]).append(' ');
                    d.add(new TextField("body", b.toString(), Field.Store.NO)); d.add(new StringField("id", "d" + i, Field.Store.YES)); d.add(new NumericDocValuesField("n", i % 100));
                    w.addDocument(d);
                }
                w.forceMerge(2);
            }
            try (var rd = DirectoryReader.open(dir)) {
                var s = new IndexSearcher(rd);
                for (String q : new String[] {"alpha AND beta", "\"gamma delta\"", "kap* -mu", "theta~1"}) {
                    var hits = s.search(new QueryParser("body", an).parse(q), 3);
                    System.out.print(q + " " + s.count(new QueryParser("body", an).parse(q)));
                    for (var h : hits.scoreDocs) System.out.print(" " + s.storedFields().document(h.doc).get("id") + ":" + String.format("%.4f", h.score));
                    System.out.println();
                }
                var sorted = s.search(MatchAllDocsQuery.class.getDeclaredConstructor().newInstance(), 3, new Sort(new SortField("n", SortField.Type.INT, true)));
                System.out.println(sorted.scoreDocs.length);
            }
        }
    }
}
