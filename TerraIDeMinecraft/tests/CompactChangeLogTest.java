import ru.gravityforest.terrainmorph.core.CompactChangeLog;

/** Regression checks for dense persistent history, including Y/negative positions. */
public final class CompactChangeLogTest {
    public static void main(String[] args) {
        CompactChangeLog.Builder<String> builder = new CompactChangeLog.Builder<>(3);
        builder.add(-1L, "stone", "dirt");
        builder.add(Long.MIN_VALUE, "grass", "moss");
        builder.add(Long.MAX_VALUE, "stone", "andesite");
        CompactChangeLog<String> log = builder.build();
        if (log.size() != 3 || log.isEmpty()) throw new AssertionError("size");
        if (log.coordinateAt(0) != -1 || log.coordinateAt(1) != Long.MIN_VALUE
                || log.coordinateAt(2) != Long.MAX_VALUE) throw new AssertionError("coordinates");
        if (!log.beforeAt(1).equals("grass") || !log.afterAt(1).equals("moss"))
            throw new AssertionError("states");
        try { builder.add(0L, "a", "b"); throw new AssertionError("builder mutated after build"); }
        catch (IllegalStateException expected) { }
        try { builder.build(); throw new AssertionError("rebuilt"); }
        catch (IllegalStateException expected) { }
        CompactChangeLog<String> prefix = log.prefix(2);
        if (prefix.size() != 2 || prefix.coordinateAt(1) != Long.MIN_VALUE)
            throw new AssertionError("prefix");
        if (log.prefix(3) != log || !log.prefix(0).isEmpty())
            throw new AssertionError("edge prefixes");
        try { log.prefix(-1); throw new AssertionError("invalid negative prefix"); }
        catch (IndexOutOfBoundsException expected) { }
        try { log.prefix(4); throw new AssertionError("invalid oversized prefix"); }
        catch (IndexOutOfBoundsException expected) { }
        CompactChangeLog.Builder<String> empty = new CompactChangeLog.Builder<>(0);
        if (!empty.build().isEmpty()) throw new AssertionError("empty");
        try { new CompactChangeLog.Builder<>(-1); throw new AssertionError("negative capacity"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("CompactChangeLogTest OK");
    }
}
