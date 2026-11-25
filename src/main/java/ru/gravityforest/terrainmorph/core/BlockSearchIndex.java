package ru.gravityforest.terrainmorph.core;

import java.util.*;
import java.util.function.BiPredicate;

/** Immutable, pre-sorted localized block search data; no registry or render references. */
public final class BlockSearchIndex {
    public record Entry(String id,String label,String lowerLabel,boolean groupEligible) {
        public Entry(String id,String label,boolean groupEligible) {
            this(id,label,label.toLowerCase(Locale.ROOT),groupEligible);
        }
    }
    private final List<Entry> entries;
    private final BiPredicate<String,String> groups;
    private final Map<String,List<Entry>> groupCache=new HashMap<>();
    private String lastGroup,lastQuery;
    private List<String> lastResult=List.of();

    public BlockSearchIndex(Collection<Entry> input,BiPredicate<String,String> groups) {
        this.groups=Objects.requireNonNull(groups);
        var sorted=new ArrayList<>(input);
        sorted.sort(Comparator.comparing(Entry::label).thenComparing(Entry::id));
        entries=List.copyOf(sorted);
    }
    private List<Entry> matching(String group) {
        return groupCache.computeIfAbsent(group,key->entries.stream().filter(e->groups.test(key,e.id())).toList());
    }
    public List<String> search(String group,String query) {
        if(Objects.equals(lastGroup,group)&&Objects.equals(lastQuery,query))return lastResult;
        var result=new ArrayList<String>();
        for(Entry e:matching(group))if(query.isEmpty()||e.id().contains(query)||e.lowerLabel().contains(query))result.add(e.id());
        lastResult=List.copyOf(result);lastGroup=group;lastQuery=query;
        return lastResult;
    }
    public List<String> group(String group) {
        return matching(group).stream().filter(Entry::groupEligible).map(Entry::id).sorted().toList();
    }
}
