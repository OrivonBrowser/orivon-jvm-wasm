// jars: lucene-core-10.6.1.jar
// release: 21
// timeout: 180
import java.nio.file.Path;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.*;
import org.apache.lucene.index.*;
import org.apache.lucene.search.*;
import org.apache.lucene.store.FSDirectory;

public class Lucene {
  public static void main(String[] args) throws Exception {
    String[] words = {"red", "green", "blue", "wasm", "java", "socket", "file", "thread"};
    try (var dir = FSDirectory.open(Path.of("index"))) {
      try (IndexWriter w = new IndexWriter(dir, new IndexWriterConfig(new StandardAnalyzer()))) {
        for (int i = 0; i < 3000; i++) { Document d = new Document(); d.add(new StringField("id", "" + i, Field.Store.YES)); d.add(new TextField("body", words[i % 8] + " " + words[(i / 8) % 8] + " " + words[(i / 64) % 8], Field.Store.NO)); w.addDocument(d); }
        w.forceMerge(1);
      }
      try (DirectoryReader r = DirectoryReader.open(dir)) {
        IndexSearcher s = new IndexSearcher(r); System.out.println(r.numDocs());
        for (String t : words) System.out.println(t + " " + s.count(new TermQuery(new Term("body", t))));
        var q = new BooleanQuery.Builder().add(new TermQuery(new Term("body", "java")), BooleanClause.Occur.MUST).add(new TermQuery(new Term("body", "wasm")), BooleanClause.Occur.MUST).build();
        for (ScoreDoc d : s.search(q, 3).scoreDocs) System.out.println(s.storedFields().document(d.doc).get("id") + " " + d.score);
      }
    }
  }
}
