package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Surface-outline preview of a stroke. Each footprint row is stored as a set of
 * nonoverlapping intervals, not one object per covered block. Large and long
 * strokes therefore retain their entire perimeter without a cell-count cutoff.
 * Preview remains separate from the server's authoritative brush application.
 */
public final class BrushStrokeSilhouette {
    public record Point(double x, double y, double z) { }
    public record Segment(Point a, Point b) { }
    private record RowSpan(int v, int from, int to) { }
    private record Span(int from, int to, int normal) { }
    private record LineKey(boolean alongU, int normal, int fixed) { }
    private record Range(int from, int to) { }

    private final List<Run> runs = new ArrayList<>();
    private long runRebuilds;
    private List<RowSpan> footprint = List.of();
    private String shape = "";
    private int radius, height;
    private long tileCount;
    private boolean changed;
    private List<Segment> cached = List.of();

    private static final class Run {
        final int axis, sign;
        final Map<Integer, Row> rows = new HashMap<>();
        int lastU, lastV, lastN;
        boolean hasSample;
        boolean dirty = true;
        List<Segment> cachedEdges = List.of();
        Run(int axis, int sign) {this.axis=axis;this.sign=sign;}

        // Rows never disappear within a run. Link adjacent rows once so
        // both sampling and outline rebuilds can walk them without boxing.
        Row row(int v) {
            Row row=rows.get(v);
            if(row!=null)return row;
            row=new Row(v);
            row.below=rows.get(v-1);
            row.above=rows.get(v+1);
            if(row.below!=null)row.below.above=row;
            if(row.above!=null)row.above.below=row;
            rows.put(v,row);
            return row;
        }
    }

    // A continuous sweep across a flat surface needs just two endpoints.
    // Promote a row to the general interval map only for gaps or depth changes.
    private static final class Row {
        final int v;
        Row below,above;
        int from, to, normal;
        NavigableMap<Integer,Span> split;

        Row(int v) {this.v=v;}

        long paint(int first,int last,int depth) {
            if(split==null) {
                if(from==to || first<=from && last>=to) {
                    if(first==from && last==to && depth==normal)return -1;
                    long fresh=(long)last-first-(to-from);
                    from=first; to=last; normal=depth;
                    return fresh;
                }
                if(depth==normal && first<=to && last>=from) {
                    if(first>=from && last<=to)return -1;
                    int oldLength=to-from;
                    from=Math.min(first,from);
                    to=Math.max(last,to);
                    return (long)to-from-oldLength;
                }
                split=new TreeMap<>();
                split.put(from,new Span(from,to,normal));
            }
            long fresh=overlay(split,first,last,depth);
            if(split.size()==1) {
                Span span=split.firstEntry().getValue();
                from=span.from(); to=span.to(); normal=span.normal();
                split=null;
            }
            return fresh;
        }

        boolean matches(Row other) {
            return other!=null && other.split==null && from==other.from
                    && to==other.to && normal==other.normal;
        }
    }

    public void clear() {
        runs.clear();
        footprint=List.of();
        shape="";
        radius=height=0;
        tileCount=0;
        runRebuilds=0;
        changed=false;
        cached=List.of();
    }

    public boolean active() {return !runs.isEmpty();}
    // Kept for callers that used to check the old 180,000-cell preview limit.
    // Interval storage has no fixed preview cutoff.
    public boolean full() {return false;}
    public long tileCount() {return tileCount;}
    public int runCount() {return runs.size();}

    public boolean append(int x,int y,int z,int faceAxis,int sign,boolean startRun,
                          String brushShape,int brushRadius,int secondRadius) {
        if(faceAxis<0 || faceAxis>2 || sign==0 || brushRadius<1 || secondRadius<1
                || !BrushFootprint.valid(brushShape))return false;
        if(!brushShape.equals(shape) || radius!=brushRadius || height!=secondRadius) {
            clear();
            shape=brushShape;
            radius=brushRadius;
            height=secondRadius;
            footprint=buildFootprint(brushShape,brushRadius,secondRadius);
        }
        Run run=runs.isEmpty()?null:runs.get(runs.size()-1);
        if(run==null || startRun || run.axis!=faceAxis || run.sign!=Integer.signum(sign)) {
            run=new Run(faceAxis,Integer.signum(sign));
            runs.add(run);
        }
        int u=faceAxis==0?z:x;
        int v=faceAxis==1?z:y;
        int normal=faceAxis==0?x:faceAxis==1?y:z;
        // Only an exact duplicate is skipped: a large brush moving by one
        // block must still extend the visible outline by that same block.
        if(run.hasSample && u==run.lastU && v==run.lastV && normal==run.lastN)return true;
        run.lastU=u;run.lastV=v;run.lastN=normal;run.hasSample=true;
        boolean edited=false;
        Row target=null;
        for(RowSpan row:footprint) {
            int first=u+row.from();
            int last=u+row.to();
            int rowV=v+row.v();
            target=target!=null && target.above!=null && target.above.v==rowV
                    ? target.above : run.row(rowV);
            long fresh=target.paint(first,last,normal);
            if(fresh<0)continue;
            tileCount+=fresh;
            edited=true;
        }
        if(!edited)return true;
        run.dirty=true;
        changed=true;
        return true;
    }

    /** Build a footprint as horizontal rows. Circle and diamond have one span per row. */
    private static List<RowSpan> buildFootprint(String shape,int radius,int height) {
        int halfV=BrushFootprint.halfV(shape,radius,height);
        ArrayList<RowSpan> rows=new ArrayList<>(halfV*2+1);
        for(int v=-halfV;v<=halfV;v++) {
            int first=Integer.MAX_VALUE,last=Integer.MIN_VALUE;
            for(int u=-radius;u<=radius;u++) {
                if(BrushFootprint.contains(shape,u,v,radius,height)) {
                    first=Math.min(first,u);
                    last=Math.max(last,u);
                }
            }
            if(first!=Integer.MAX_VALUE)rows.add(new RowSpan(v,first,last+1));
        }
        return List.copyOf(rows);
    }

    /**
     * Overwrite a horizontal interval (last sample wins for the face depth).
     * Return -1 for no change. Zero new cells may still mean a depth change.
     */
    private static long overlay(NavigableMap<Integer,Span> row,int first,int last,int normal) {
        Map.Entry<Integer,Span> before=row.floorEntry(first);
        if(before!=null && before.getValue().from()<=first
                && before.getValue().to()>=last && before.getValue().normal()==normal)
            return -1;
        long fresh=last-first;
        Map.Entry<Integer,Span> entry=before!=null && before.getValue().to()>first
                ? before : row.ceilingEntry(first);
        while(entry!=null && entry.getValue().from()<last) {
            Span old=entry.getValue();
            Map.Entry<Integer,Span> next=row.higherEntry(entry.getKey());
            int overlap=Math.max(0,Math.min(last,old.to())-Math.max(first,old.from()));
            fresh-=overlap;
            row.remove(entry.getKey());
            if(old.from()<first)row.put(old.from(),new Span(old.from(),first,old.normal()));
            if(old.to()>last)row.put(last,new Span(last,old.to(),old.normal()));
            entry=next;
        }
        int from=first,to=last;
        Map.Entry<Integer,Span> left=row.lowerEntry(from);
        if(left!=null && left.getValue().to()==from && left.getValue().normal()==normal) {
            from=left.getValue().from();
            row.remove(left.getKey());
        }
        Map.Entry<Integer,Span> right=row.ceilingEntry(to);
        if(right!=null && right.getValue().from()==to && right.getValue().normal()==normal) {
            to=right.getValue().to();
            row.remove(right.getKey());
        }
        row.put(from,new Span(from,to,normal));
        return fresh;
    }

    public List<Segment> outline() {
        if(!changed)return cached;
        // A stroke can contain many disconnected runs (face changes or path
        // breaks). Only the last run is normally edited while drawing. Reuse
        // the complete, immutable geometry of unchanged runs instead of
        // rebuilding and resorting every historical row on each preview tick.
        int size=0;
        for(Run run:runs) {
            if(run.dirty) {
                ArrayList<Segment> edges=new ArrayList<>();
                appendRunEdges(run,edges);
                run.cachedEdges=List.copyOf(edges);
                run.dirty=false;
                runRebuilds++;
            }
            size+=run.cachedEdges.size();
        }
        if(runs.size()==1) {
            cached=runs.getFirst().cachedEdges;
        } else {
            ArrayList<Segment> result=new ArrayList<>(size);
            for(Run run:runs) result.addAll(run.cachedEdges);
            cached=List.copyOf(result);
        }
        changed=false;
        return cached;
    }

    /** Diagnostic counter: number of run outlines actually rebuilt. */
    public long runRebuilds() { return runRebuilds; }

    private static void appendRunEdges(Run run,List<Segment> result) {
        Map<LineKey,List<Range>> lines=new HashMap<>();
        for(Row row:run.rows.values()) {
            int v=row.v;
            Row below=row.below;
            if(row.split==null) {
                // Emit a rectangle once for a band of identical rows. Map
                // iteration order is irrelevant: only its lowest row emits.
                if(row.matches(below))continue;
                int end=v+1;
                Row above=row.above;
                while(row.matches(above)) {
                    end++;
                    above=above.above;
                }
                add(lines,new LineKey(false,row.normal,row.from),v,end);
                add(lines,new LineKey(false,row.normal,row.to),v,end);
                appendUncovered(lines,new LineKey(true,row.normal,v),row.from,row.to,below);
                appendUncovered(lines,new LineKey(true,row.normal,end),row.from,row.to,above);
                continue;
            }
            Row above=row.above;
            Span previous=null;
            for(Span span:row.split.values()) {
                // Vertical borders only at an actual gap. A change in surface
                // height is not a gap and must not draw an interior seam.
                if(previous==null || previous.to()<span.from())
                    add(lines,new LineKey(false,span.normal(),span.from()),v,v+1);
                if(previous!=null && previous.to()<span.from())
                    add(lines,new LineKey(false,previous.normal(),previous.to()),v,v+1);
                appendUncovered(lines,new LineKey(true,span.normal(),v),span.from(),span.to(),below);
                appendUncovered(lines,new LineKey(true,span.normal(),v+1),span.from(),span.to(),above);
                previous=span;
            }
            if(previous!=null)add(lines,new LineKey(false,previous.normal(),previous.to()),v,v+1);
        }
        for(Map.Entry<LineKey,List<Range>> entry:lines.entrySet()) {
            LineKey line=entry.getKey();
            List<Range> ranges=entry.getValue();
            ranges.sort(Comparator.comparingInt(Range::from));
            int first=Integer.MIN_VALUE,last=Integer.MIN_VALUE;
            for(Range range:ranges) {
                if(first!=Integer.MIN_VALUE && range.from()>last) {
                    addSegment(run,line,first,last,result);
                    first=range.from();last=range.to();
                } else if(first==Integer.MIN_VALUE) {
                    first=range.from();last=range.to();
                } else last=Math.max(last,range.to());
            }
            if(first!=Integer.MIN_VALUE)addSegment(run,line,first,last,result);
        }
    }

    /** Draw horizontal edges only where the adjacent row has no coverage. */
    private static void appendUncovered(Map<LineKey,List<Range>> lines,LineKey line,
                                        int first,int last,Row adjacent) {
        if(adjacent==null) {add(lines,line,first,last);return;}
        if(adjacent.split==null) {
            add(lines,line,first,Math.min(last,adjacent.from));
            add(lines,line,Math.max(first,adjacent.to),last);
            return;
        }
        NavigableMap<Integer,Span> neighbor=adjacent.split;
        int cursor=first;
        Map.Entry<Integer,Span> entry=neighbor.floorEntry(first);
        if(entry==null || entry.getValue().to()<=first)entry=neighbor.ceilingEntry(first);
        while(entry!=null && cursor<last && entry.getValue().from()<last) {
            Span span=entry.getValue();
            if(span.from()>cursor)add(lines,line,cursor,Math.min(last,span.from()));
            cursor=Math.max(cursor,Math.min(last,span.to()));
            entry=neighbor.higherEntry(entry.getKey());
        }
        if(cursor<last)add(lines,line,cursor,last);
    }

    private static void add(Map<LineKey,List<Range>> lines,LineKey line,int first,int last) {
        if(first<last)lines.computeIfAbsent(line,k->new ArrayList<>()).add(new Range(first,last));
    }
    private static void addSegment(Run run,LineKey line,int first,int last,List<Segment> result) {
        if(first==last)return;
        double outward=run.sign>0?1.023:-0.023;
        Point a=world(run.axis,line.alongU()?first:line.fixed(),
                line.alongU()?line.fixed():first,line.normal()+outward);
        Point b=world(run.axis,line.alongU()?last:line.fixed(),
                line.alongU()?line.fixed():last,line.normal()+outward);
        result.add(new Segment(a,b));
    }
    private static Point world(int axis,double u,double v,double normal) {
        return switch(axis) {
            case 0 -> new Point(normal,v,u);
            case 1 -> new Point(u,normal,v);
            default -> new Point(u,v,normal);
        };
    }
}
