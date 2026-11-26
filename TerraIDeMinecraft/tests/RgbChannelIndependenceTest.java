import ru.gravityforest.terrainmorph.core.HsvColor;

public class RgbChannelIndependenceTest {
    public static void main(String[] args) {
        int[] colors = {0, 0xFFFFFF, 0x89C92E, 0x010203, 0xF8C381, 0xABCDEF};
        int[] masks = {0x00FFFF, 0xFF00FF, 0xFFFF00};
        for(int rgb : colors) {
            for(int channel=0;channel<3;channel++) {
                for(int value=0;value<256;value++) {
                    int exact=HsvColor.channel(rgb,channel,value);
                    assert (exact&masks[channel])==(rgb&masks[channel])
                            : "Changing an RGB channel must not alter the two others";
                    assert (exact >> (16-channel*8) & 255)==value;
                }
            }
        }
        // RGB->rounded HSV->RGB loses precision; the UI must display its exact RGB cache.
        int sample=0x89C92E;
        int[] hsv=HsvColor.hsv(sample);
        int rounded=HsvColor.rgb(hsv[0],hsv[1],hsv[2]);
        assert HsvColor.channel(sample,0,20)==0x14C92E;
        if(rounded!=sample)System.out.println("Rounded HSV is not an exact RGB source of truth");
        System.out.println("RgbChannelIndependenceTest OK");
    }
}
