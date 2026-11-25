package ru.gravityforest.terrainmorph.client;
import java.util.*;
import ru.gravityforest.terrainmorph.core.GridScrollbar;

/** Per-dialog state and catalog lifetime; no screen or widget references. */
final class BlockPickerState {
    String mode,category,notice="";
    int scroll,grab=-1;
    final MaskBlockCatalog.Session catalog=new MaskBlockCatalog.Session();
    void open(String next){mode=next;category="all";notice="";resetScroll();catalog.clear();}
    void close(){mode=null;category=null;resetScroll();catalog.clear();}
    void resetScroll(){scroll=0;grab=-1;}
    boolean groupMode(){return "target".equals(mode);}
    List<String> entries(String query,boolean glazed){return catalog.search(groupMode()?category:"all",query.trim().toLowerCase(Locale.ROOT),glazed);}
    record Layout(int x,int y,int width,int height,int columns,int listTop,int rows){
        int cellWidth(){return (width-38)/columns;}
        int trackX(){return x+width-21;}
        int trackY(){return y+listTop;}
        GridScrollbar metrics(int size,int scroll){return GridScrollbar.of(size,columns,rows,rows*49-3,scroll);}
    }
    private Layout lastLayout;
    private int lastWidth,lastHeight;
    private String lastMode;
    Layout layout(int width,int height){
        if(lastLayout!=null&&lastWidth==width&&lastHeight==height&&Objects.equals(lastMode,mode))return lastLayout;
        int w=Math.max(210,Math.min(520,width-24)),h=Math.max(190,Math.min(430,height-24));
        int top=groupMode()?156:"source".equals(mode)?131:106;
        lastWidth=width;lastHeight=height;lastMode=mode;
        return lastLayout=new Layout((width-w)/2,(height-h)/2,w,h,w<410?3:4,top,Math.max(1,(h-top-35)/49));
    }
}
