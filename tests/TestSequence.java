package io.github.hoffo1987.riva;
import java.util.*;

public final class TestSequence {
    private static int count;
    static void expect(boolean v) { if (!v) throw new AssertionError("case " + count); ++count; }
    public static void main(String[] args) {
        String stamp = "20261229_112233_456";
        String prefix = "Instagram_" + stamp;
        String old = "TikTok_20261110_092244_555";
        String one = prefix + "_001of004.jpg", second = prefix + "_002of004.jpg";
        String third = prefix + "_003of004.mp4", fourth = prefix + "_004of004.jpg";
        String another = old + "_001of002.jpg", last = old + "_002of002.jpg";
        String legacy = "Instagram_20261010_134422_456.jpg";
        expect(("Instagram_"+Sequence.suffix(stamp, 1, 4)+".jpg").equals(one));
        expect(Sequence.suffix(stamp, 1, 1).equals(stamp));
        expect(Sequence.suffix(stamp, 100, 100).endsWith("_100of100"));
        expect(Sequence.parse(third).label().equals("3/4"));
        expect(Sequence.parse(prefix+"_000of004.jpg")==null);
        expect(Sequence.parse(prefix+"_001of102.jpg")==null);
        expect(Sequence.parse(prefix+"_007of004.jpg")==null);
        expect(Sequence.parse(legacy)==null);
        List<String> a = new ArrayList<>(Arrays.asList(second, last, another, fourth, third, one, legacy));
        Sequence.arrange(a, Sequence::parse, false);
        expect(a.equals(Arrays.asList(one, second, third, fourth, another, last, legacy)));
        Sequence.arrange(a, Sequence::parse, true);
        expect(a.equals(Arrays.asList(legacy, another, last, one, second, third, fourth)));
        a.remove(second);
        Sequence.arrange(a, Sequence::parse, true);
        expect(a.equals(Arrays.asList(one, third, fourth, another, last, legacy)));
        System.out.println("OK "+count+" sequence checks");
    }
}
