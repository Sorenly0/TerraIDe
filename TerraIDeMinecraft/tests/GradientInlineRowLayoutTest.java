import ru.gravityforest.terrainmorph.client.GradientPanelLayout;
import ru.gravityforest.terrainmorph.client.EditorPanelSizing;

public final class GradientInlineRowLayoutTest {
    public static void main(String[] args) {
        int assertions=0;
        for(int toolWidth=112;toolWidth<=208;toolWidth++) {
            int x=75;
            int w=toolWidth-12;
            int controls=GradientPanelLayout.controlsX(x,w);
            int labelX=x+20;
            if(controls-labelX<25) throw new AssertionError("No label room: "+toolWidth);
            int barX=GradientPanelLayout.barX(x-4);
            int barW=GradientPanelLayout.barWidth(toolWidth);
            if(barX< x || barX+barW+35>x+w+10) throw new AssertionError("Bar/percent outside: "+toolWidth);
            assertions++;
        }
        if(GradientPanelLayout.CONTROL_OFFSET_Y+GradientPanelLayout.CONTROL_HEIGHT>
                GradientPanelLayout.PERCENT_OFFSET_Y)
            throw new AssertionError("Buttons overlap the lower percentage row");
        if(GradientPanelLayout.BAR_OFFSET_Y+3>=GradientPanelLayout.ROW_HEIGHT)
            throw new AssertionError("Track overlaps the following row");
        assertions+=2;
        for(int row=0;row<25;row++) {
            int y=200+row*GradientPanelLayout.ROW_HEIGHT;
            if(!GradientPanelLayout.hitsWeightTrack(y,y+GradientPanelLayout.BAR_OFFSET_Y))
                throw new AssertionError("Percentage track not clickable at row "+row);
            if(GradientPanelLayout.hitsWeightTrack(y,y+GradientPanelLayout.ROW_HEIGHT))
                throw new AssertionError("Drag area spills into next palette row "+row);
            assertions+=2;
        }
        for(int height=400;height<=1200;height+=20) {
            int reserved=EditorPanelSizing.historyHeight(height,true,false);
            int expanded=EditorPanelSizing.historyHeight(height,true,true);
            if(reserved>=expanded)throw new AssertionError("Cannot expand history: "+height);
            if(reserved>=height/3)throw new AssertionError("Palette loses too much height: "+height);
            assertions+=2;
        }
        System.out.println("GradientInlineRowLayoutTest PASS: "+assertions);
    }
}
