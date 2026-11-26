package ru.gravityforest.terrainmorph.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Stroke-local cache. Source equality follows HashMap semantics; the inner
 * table uses primitive RGB keys. A null value is a genuine cached result.
 * No per-color Integer or HashMap.Node allocation.
 */
public final class ColorMatchMemo<K,V> {
    private static final Object NULL=new Object();
    private final Map<K,Colors> matches=new HashMap<>();
    private int size;
    private Colors lastColors;
    private K lastSource;

    private Colors colors(K source,boolean create) {
        if(lastColors!=null && java.util.Objects.equals(lastSource,source))return lastColors;
        Colors table=matches.get(source);
        if(table==null&&create){table=new Colors();matches.put(source,table);}
        lastSource=source;lastColors=table;
        return table;
    }
    public boolean contains(K source,int targetRgb) {
        Colors table=colors(source,false);
        return table!=null&&table.find(targetRgb)!=null;
    }
    @SuppressWarnings("unchecked")
    public V get(K source,int targetRgb) {
        Colors table=colors(source,false);
        Object value=table==null?null:table.find(targetRgb);
        return value==NULL?null:(V)value;
    }
    public void put(K source,int targetRgb,V match) {
        if(colors(source,true).put(targetRgb,match==null?NULL:match))size++;
    }
    public int size(){return size;}
    public void clear(){matches.clear();lastSource=null;lastColors=null;size=0;}

    private static final class Colors {
        private int[] keys=new int[8];
        private Object[] values=new Object[8];
        private int used;
        private static int hash(int key) {
            int h=key*0x9e3779b9;
            return h^(h>>>16);
        }
        private int slot(int key) {
            int mask=keys.length-1,i=hash(key)&mask;
            while(values[i]!=null && keys[i]!=key)i=(i+1)&mask;
            return i;
        }
        Object find(int key){return values[slot(key)];}
        boolean put(int key,Object value) {
            int i=slot(key);
            if(values[i]!=null){values[i]=value;return false;}
            if(used+1>keys.length*2/3) {
                int[] oldKeys=keys;Object[] oldValues=values;
                keys=new int[oldKeys.length*2];values=new Object[keys.length];
                for(int j=0;j<oldKeys.length;j++)if(oldValues[j]!=null){
                    int k=slot(oldKeys[j]);keys[k]=oldKeys[j];values[k]=oldValues[j];
                }
                i=slot(key);
            }
            keys[i]=key;values[i]=value;used++;return true;
        }
    }
}
