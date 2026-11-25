import ru.gravityforest.terrainmorph.client.HsvPanelLayout;

public class HsvPanelLayoutTest {
    public static void main(String[] args) {
        int wide=HsvPanelLayout.pickerSize(236,896);
        assert wide==136;
        assert HsvPanelLayout.paletteWidth(236,wide)>=60;
        assert HsvPanelLayout.paletteX(10,wide)==10+wide+HsvPanelLayout.PALETTE_GAP;
        assert HsvPanelLayout.palettePatchHeight(wide) >= wide-2;
        assert HsvPanelLayout.palettePatchY(HsvPanelLayout.PICKER_Y)+HsvPanelLayout.palettePatchHeight(wide)
                < HsvPanelLayout.paletteRibbonY(HsvPanelLayout.PICKER_Y,wide);
        assert HsvPanelLayout.paletteRibbonY(HsvPanelLayout.PICKER_Y,wide)+7
                < HsvPanelLayout.PICKER_Y+wide+8+19;
        assert HsvPanelLayout.palettePatchHeight(60)>=40;
        assert HsvPanelLayout.paletteTitleY(HsvPanelLayout.PICKER_Y)
                < HsvPanelLayout.palettePatchY(HsvPanelLayout.PICKER_Y);
        assert HsvPanelLayout.palettePatchY(HsvPanelLayout.PICKER_Y)==HsvPanelLayout.PICKER_Y;
        assert HsvPanelLayout.pickerSize(174,540)==78;
        assert HsvPanelLayout.rgbY(295,2)==337;
        assert HsvPanelLayout.textureY(295,0)>HsvPanelLayout.rgbY(295,2)+17;
        assert HsvPanelLayout.textureY(295,1)>HsvPanelLayout.textureY(295,0)+17;
        assert HsvPanelLayout.matchesY(295)>HsvPanelLayout.textureY(295,1)+17;
        // Regression for the 0.7.18 overlap: the "БЛОКИ" section must clear
        // the second texture track and leave a gap before the first card.
        assert HsvPanelLayout.matchesHeaderY(295) >= HsvPanelLayout.textureY(295, 1) + 17 + 7;
        assert HsvPanelLayout.matchesY(295) >= HsvPanelLayout.matchesHeaderY(295) + 20;
        // In a 450 GUI-pixel tall window, eight recommendations must still
        // fit in the readable two-column/four-row layout.
        int compactRgbY=HsvPanelLayout.PICKER_Y + HsvPanelLayout.pickerSize(236, 450) + 8 + 19;
        int compactTop=HsvPanelLayout.matchesY(compactRgbY);
        assert HsvPanelLayout.columns(450, compactTop, 236, 8)==2;
        assert HsvPanelLayout.visibleMatches(450, compactTop, 2, 8)==8;
        assert compactTop + 4 * HsvPanelLayout.MATCH_ROW <= 450 - 8;
        int pickerY=HsvPanelLayout.PICKER_Y+wide+8+19;
        int listTop=HsvPanelLayout.matchesY(pickerY);
        int columns=HsvPanelLayout.columns(896,listTop,236,8);
        assert columns==2;
        assert HsvPanelLayout.visibleMatches(896,listTop,columns,8)==8;
        assert HsvPanelLayout.cellY(listTop,columns,7)==listTop+3*HsvPanelLayout.MATCH_ROW;
        assert HsvPanelLayout.cellX(500,236,columns,7)>HsvPanelLayout.cellX(500,236,columns,6);
        assert HsvPanelLayout.cellX(500,236,columns,7)+HsvPanelLayout.cellWidth(236,columns)<=736;
        // Shorter windows switch to four columns, retaining all eight choices.
        assert HsvPanelLayout.columns(453,390,236,8)==4;
        assert HsvPanelLayout.visibleMatches(453,390,4,8)==8;
        assert HsvPanelLayout.maximumScroll(8,8)==0;
        assert HsvPanelLayout.maximumScroll(8,3)==5;
        System.out.println("HsvPanelLayoutTest OK");
    }
}
