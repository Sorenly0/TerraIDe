package ru.gravityforest.terrainmorph.client;

public final class BrushDragSamplingTest {
    public static void main(String[] args) {
        int checks=0;
        for(int delta=0;delta<=4096;delta++) {
            int count=BrushDragSampling.steps(200,300,200+delta,300);
            int expected=Math.min(64,Math.max(1,(delta+15)/16));
            if(count!=expected)throw new AssertionError("Wrong step count at "+delta+": "+count);
            checks++;
        }
        if(BrushDragSampling.steps(4,6,4,6)!=1)throw new AssertionError("Stationary cursor should still sample the camera ray");
        if(!BrushDragSampling.shouldSample(0,1))throw new AssertionError("First event suppressed");
        if(BrushDragSampling.shouldSample(50_000_000L,53_000_000L))throw new AssertionError("No throttle");
        if(!BrushDragSampling.shouldSample(50_000_000L,62_000_000L))throw new AssertionError("Event missed after sampling interval");
        if(!BrushDragSampling.shouldSample(80_000_000L,1))throw new AssertionError("Monotonic clock wrap");
        if(BrushDragSampling.steps(Double.NaN,0,0,0)!=1)throw new AssertionError("Nonfinite screen coordinate");
        System.out.println("PASS: "+checks+" dense drag sampling schedules and rate limits");
    }
}
