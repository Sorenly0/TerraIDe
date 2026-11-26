package ru.gravityforest.terrainmorph.core;

/** Row-based scrollbar geometry shared by rendering and mouse handling. */
public record GridScrollbar(int maxScroll,int trackHeight,int thumbHeight,int thumbTop) {
    public static GridScrollbar of(int items,int columns,int visibleRows,int trackHeight,int scroll) {
        if(items<0||columns<1||visibleRows<1||trackHeight<1)throw new IllegalArgumentException("grid");
        int rows=(int)(((long)items+columns-1)/columns);
        int max=Math.max(0,rows-visibleRows);
        int thumb=max==0?trackHeight:Math.clamp((int)Math.round(trackHeight*(double)visibleRows/rows),Math.min(12,trackHeight),trackHeight);
        int top=max==0?0:(int)Math.round((trackHeight-thumb)*(double)Math.clamp(scroll,0,max)/max);
        return new GridScrollbar(max,trackHeight,thumb,top);
    }
    public int scrollAt(double top) {
        int travel=trackHeight-thumbHeight;
        if(maxScroll==0||travel==0)return 0;
        return (int)Math.round(Math.clamp(top/travel,0.0,1.0)*maxScroll);
    }
}
