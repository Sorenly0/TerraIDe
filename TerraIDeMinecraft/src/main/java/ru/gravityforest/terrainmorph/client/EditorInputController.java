package ru.gravityforest.terrainmorph.client;

import java.io.IOException;
import ru.gravityforest.terrainmorph.client.EditorChromeRenderer.CompactLabel;
import ru.gravityforest.terrainmorph.client.EditorChromeRenderer.ToolGlyph;
import ru.gravityforest.terrainmorph.client.EditorChromeRenderer.TabGlyph;
import ru.gravityforest.terrainmorph.client.ToolCatalog.Tool;
import static ru.gravityforest.terrainmorph.client.ToolCatalog.*;
import static ru.gravityforest.terrainmorph.client.MaskBlockCatalog.blockLabel;
import static ru.gravityforest.terrainmorph.client.EditorShortcuts.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import ru.gravityforest.terrainmorph.core.MaterialFamily;
import ru.gravityforest.terrainmorph.core.ToolMaterialPolicy;
import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.GradientPalette;
import ru.gravityforest.terrainmorph.core.BrushFootprint;
import ru.gravityforest.terrainmorph.core.GradientWeights;
import ru.gravityforest.terrainmorph.core.GradientCategories;
import ru.gravityforest.terrainmorph.core.PaintMask;
import ru.gravityforest.terrainmorph.core.PerceptualPalette;
import ru.gravityforest.terrainmorph.core.GradientImport;
import ru.gravityforest.terrainmorph.core.NatureSettingsProfile;
import ru.gravityforest.terrainmorph.core.NatureBrush;
import ru.gravityforest.terrainmorph.core.NatureEnvironment;
import ru.gravityforest.terrainmorph.core.GeologyProfile;
import ru.gravityforest.terrainmorph.core.HsvColor;
import ru.gravityforest.terrainmorph.core.MaskRules;
import ru.gravityforest.terrainmorph.core.SourceBlockMask;
import ru.gravityforest.terrainmorph.core.MaskBlockCategories;
import ru.gravityforest.terrainmorph.core.OperationTimeline;
import ru.gravityforest.terrainmorph.core.GradientHelp;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;
import ru.gravityforest.terrainmorph.client.TerrainMorphScreen.HelpTip;
import ru.gravityforest.terrainmorph.client.TerrainMorphScreen.RecentBlockWidget;
import ru.gravityforest.terrainmorph.client.TerrainMorphScreen.ToolListWidget;


/** Routes mouse and keyboard input, preserving modal priority. */
final class EditorInputController {
    private final TerrainMorphScreen host;
    EditorInputController(TerrainMorphScreen host){this.host=host;}
    boolean mouseClicked(Click click, boolean doubled) {
        if(host.natureEnvironmentOpen)return host.clickEnvironmentDialog(click);
        if (host.manualOpen) {
            int mw=Math.min(540,host.width-32),mx=(host.width-mw)/2,my=(host.height-Math.min(360,host.height-28))/2;
            if(click.y()>=my+37 && click.y()<my+61 && click.x()>=mx+10 && click.x()<mx+mw-10) {
                host.manualPage=Math.clamp((int)((click.x()-mx-10)/(double)(mw-20)*7),0,6);
                host.manualToolIndex=-1;
                host.rebindAction=null;
            } else if(host.manualPage==3 && click.button()==0 && click.x()>=mx+16 && click.x()<mx+mw-16
                    && click.y()>=my+72 && click.y()<my+96) {
                TerrainMorphScreen.SETTINGS.hoverTips=!TerrainMorphScreen.SETTINGS.hoverTips;
                TerrainMorphScreen.savePreferences();
            } else if(host.manualPage==6 && click.y()>=my+73 && click.y()<my+73+8*29
                    && click.x()>=mx+13 && click.x()<mx+mw-13) {
                int column=click.x()<mx+mw/2?0:1;
                int row=(int)((click.y()-my-73)/29);
                host.applyCorrectionSetting(column*8+row);
            } else if(host.manualPage==2 && click.y()>=my+88 && click.y()<my+124
                    && click.x()>=mx+17 && click.x()<mx+mw-17) {
                TerrainMorphScreen.SETTINGS.gradientLimit = ru.gravityforest.terrainmorph.core.GradientLimit.next(TerrainMorphScreen.SETTINGS.gradientLimit);
                TerrainMorphScreen.SETTINGS.send("terrainfx gradient limit " + TerrainMorphScreen.SETTINGS.gradientLimit);
                TerrainMorphScreen.savePreferences();
                host.refreshLayout();
            } else if(host.manualPage==4 && click.y()>=my+82 && click.y()<my+112
                    && click.x()>=mx+17 && click.x()<mx+mw-17) {
                TerrainMorphScreen.SETTINGS.affectOtherBlocks=!TerrainMorphScreen.SETTINGS.affectOtherBlocks;
                TerrainMorphScreen.SETTINGS.send("terrainfx affect-other-blocks " + (TerrainMorphScreen.SETTINGS.affectOtherBlocks ? 1 : 0));
                TerrainMorphScreen.savePreferences();
                host.refreshLayout();
            } else if(host.manualPage==4 && click.y()>=my+194 && click.y()<my+225
                    && click.x()>=mx+17 && click.x()<mx+mw-17) {
                TerrainMorphScreen.SETTINGS.fastChunkWrites=!TerrainMorphScreen.SETTINGS.fastChunkWrites;
                TerrainMorphScreen.SETTINGS.send("terrainfx fast-chunk-writes " + (TerrainMorphScreen.SETTINGS.fastChunkWrites ? 1 : 0));
                TerrainMorphScreen.savePreferences();
                host.refreshLayout();
            } else if(host.manualPage==0 && click.y()>=my+72 && click.y()<my+72+6*27
                    && click.x()>=mx+12 && click.x()<mx+mw-12) {
                int column=click.x()<mx+mw/2?0:1;
                int row=Math.clamp((int)((click.y()-my-72)/27),0,5);
                int index=column*6+row;
                if(index<SHORTCUT_ACTIONS.length) {
                    host.rebindAction=SHORTCUT_ACTIONS[index];
                    host.rebindMessage="Нажми свободную букву для: "+SHORTCUT_LABELS[index];
                }
            } else if(host.manualPage==5 && click.y()>=my+68 && click.y()<my+92) {
                host.manualCategoryIndex=Math.floorMod(host.manualCategoryIndex+(click.x()<mx+mw/2?-1:1),5);
                host.manualToolIndex=-1;
            } else if(host.manualPage==5 && host.manualToolIndex>=0 && click.y()>my+Math.min(360,host.height-28)-39) {
                host.manualToolIndex=-1;
            } else if(host.manualPage==5 && click.y()>=my+102 && click.y()<my+102+9*29) {
                Tool[][] catalog={TONAL,COLOUR,MORPHOLOGY,SMOOTHING,NATURE};
                int row=(int)((click.y()-my-102)/29);
                if(row<catalog[host.manualCategoryIndex].length) host.manualToolIndex=row;
            } else if(click.y()<my || click.y()>my+Math.min(360,host.height-28) || click.x()<mx || click.x()>mx+mw
                    || click.y()<my+34 && click.x()>mx+mw-38) {
                host.manualOpen=false;
                host.refreshLayout();
            }
            return true;
        }
        if(host.picker.mode!=null)return host.clickMaskDialog(click);
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && "masks".equals(TerrainMorphScreen.SETTINGS.rightPanel)
                && TerrainMorphScreen.SETTINGS.heightMaskEnabled && !host.manualOpen && host.optionMenuKind==null) {
            if(click.x()>=host.rx()+7 && click.x()<=host.rx()+host.pw()-7) {
                if(click.y()>=MaskPageLayout.LOWER_SLIDER_HIT_TOP
                        && click.y()<=MaskPageLayout.LOWER_SLIDER_HIT_BOTTOM)host.heightMaskDrag=0;
                else if(click.y()>=MaskPageLayout.UPPER_SLIDER_HIT_TOP
                        && click.y()<=MaskPageLayout.UPPER_SLIDER_HIT_BOTTOM)host.heightMaskDrag=1;
                if(host.heightMaskDrag>=0) {
                    host.updateHeightMaskSlider(host.heightMaskDrag,click.x());return true;
                }
            }
        }
        if(host.hsvEyedropperActive && !host.anyModalOpen() && host.isWorld(click.x(),click.y())) {
            if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT || click.button()==GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                host.sampleHsvAt(click.x(),click.y());host.refresh();return true;
            }
        }
        
        if(host.optionMenuKind!=null){
            String[] choices=OptionMenuChoices.optionMenuLabels(host.optionMenuKind);
            int rowH=18,top=host.optionMenuY+17;
            if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && click.x()>=host.optionMenuX && click.x()<host.optionMenuX+host.optionMenuW
                    && click.y()>=top && click.y()<top+choices.length*rowH){
                host.selectOptionMenu((int)((click.y()-top)/rowH));return true;
            }
            host.optionMenuKind=null;host.refreshLayout();return true;
        }
        if(host.gradientEditorOpen && !host.insideGradientPopup(click.x(),click.y())){
            host.gradientEditorOpen=false;host.refreshLayout();return true;
        }
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && !host.anyModalOpen()
                && host.gradientInlineBarHit(click.x(),click.y()))return true;
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if(ToolMaterialPolicy.hasExplicitBlockPicker(TerrainMorphScreen.SETTINGS.tool)
                    && click.x()>=host.recentTrackX() && click.x()<=host.recentTrackX()+host.recentTrackW()
                    && click.y()>=host.recentTrackY()-1 && click.y()<=host.recentTrackY()+6
                    && host.maxRecentOffset()>0) {
                host.recentScrollbarDrag=true;host.updateRecentScroll(click.x());return true;
            }
            if(click.x()>=host.listX()+host.listW()-7 && click.x()<=host.listX()+host.listW()+1
                    && click.y()>=host.listScrollbarTop() && click.y()<=host.listScrollbarTop()+host.listScrollbarHeight()
                    && host.maxToolScroll()>0) {
                host.toolScrollbarDrag=true;host.updateToolListScroll(click.y());return true;
            }
            if(click.x()>=host.toolX()+host.toolW()-10 && click.x()<=host.toolX()+host.toolW()+1
                    && click.y()>=host.settingsScrollbarTop() && click.y()<=host.toolSectionBottom()
                    && host.maxSettingsScroll()>0) {
                host.settingsScrollbarDrag=true;host.updateSettingsScroll(click.y());return true;
            }
        }
        int logTop=host.historyTop();
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && click.x()>=host.toolX() &&
                click.x()<host.toolX()+host.toolW() && click.y()>=logTop+29 && click.y()<host.height-6) {
            if(click.x()>=host.toolX()+host.toolW()-12) {
                int usable=host.historyRows()*14-12;
                int y=(int)(click.y()-(logTop+26));
                host.operationScroll=Math.clamp((int)Math.round(Math.max(0,y)/Math.max(1.0,usable)
                        *Math.max(0,TerrainMorphScreen.OPERATIONS.size()-host.historyRows())),0,Math.max(0,TerrainMorphScreen.OPERATIONS.size()-host.historyRows()));
            }
            return true;
        }
        if(TerrainMorphScreen.SETTINGS.rightPanel.equals("help") && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            int control=-1;
            double xx=click.x(),yy=click.y();
            if(xx>=host.hsvX()&&xx<=host.hsvX()+host.hsvSize()&&yy>=host.hsvY()&&yy<=host.hsvY()+host.hsvSize())control=4;
            else if(xx>=host.hsvX()&&xx<=host.hsvX()+host.hsvSize()&&yy>=host.hueY()-2&&yy<=host.hueY()+12)control=3;
            else if(xx>=host.hsvX()&&xx<=host.hsvX()+host.pw()-22){
                for(int i=0;i<3;i++)if(yy>=HsvPanelLayout.rgbY(host.rgbY(),i)+10
                        &&yy<=HsvPanelLayout.rgbY(host.rgbY(),i)+21)control=i;
                for(int i=0;i<2;i++)if(yy>=HsvPanelLayout.textureY(host.rgbY(),i)+11
                        &&yy<=HsvPanelLayout.textureY(host.rgbY(),i)+22)control=i+5;
            }
            if(control>=0){host.helpDrag=control;host.updateHsvControl(control,xx,yy);return true;}
        }
        if(host.isWorld(click.x(),click.y())) {host.lastWorldX=click.x();host.lastWorldY=click.y();}
        if (click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (host.gradientEditorOpen && !TerrainMorphScreen.SETTINGS.paletteSettingsOpen) {
                List<Integer> visible=host.visibleStops();
                for(int row=0;row<host.visibleStopRows();row++) {
                    if(host.stopScroll+row>=visible.size())break;
                    int index=visible.get(host.stopScroll+row);
                    int sy=host.stopListY()+row*TerrainMorphScreen.STOP_ROW;
                    if(click.x()>=host.gradientPopupX()+6 && click.x()<host.gradientPopupX()+25 && click.y()>=sy && click.y()<sy+19) {
                        host.stopReorderFrom=index;host.stopReorderTo=index;return true;
                    }
                    if(host.controlDown() && click.x()>=host.gradientPopupX()+26 && click.x()<host.gradientPopupX()+host.gradientPopupWidth()-32
                            && click.y()>=sy && click.y()<sy+23) {
                        String id=TerrainMorphScreen.SETTINGS.gradientStops.get(index);
                        if(!host.multiSelectedStops.add(id))host.multiSelectedStops.remove(id);
                        return true;
                    }
                }
            }
            if (host.gradientEditorOpen && click.x() >= host.gradientPopupX()+7 && click.x() <= host.gradientPopupX()+host.gradientPopupWidth()-7
                    && click.y() >= host.gradientSoftnessY() && click.y() <= host.gradientSoftnessY()+20) {
                host.softnessDrag=true;
                host.updateGradientSoftness(click.x());
                return true;
            }
            List<Integer> visible=host.visibleStops();
            for(int row=0;row<(TerrainMorphScreen.SETTINGS.paletteSettingsOpen?0:host.visibleStopRows());row++) {
                int at=host.stopScroll+row;
                if(at>=visible.size())break;
                int by=host.stopListY()+row*TerrainMorphScreen.STOP_ROW+19;
                if(click.x()>=host.gradientPopupX()+25&&click.x()<=host.gradientPopupX()+host.gradientPopupWidth()-72 && click.y()>=by&&click.y()<=by+10) {
                    host.weightDrag=visible.get(at);host.rememberPalette();
                    host.changeWeight(host.weightDrag,click.x());return true;
                }
            }
            if (host.gradientEditorOpen && !TerrainMorphScreen.SETTINGS.paletteSettingsOpen && click.x() >= host.gradientPopupX()+host.gradientPopupWidth()-12 && click.x() <= host.gradientPopupX()+host.gradientPopupWidth()-2
                    && click.y() >= host.stopTrackY && click.y() <= host.stopTrackY+host.stopTrackH) {
                host.stopScrollbarDrag=true;
                host.updateStopScroll(click.y());
                return true;
            }
            if (host.gradientEditorOpen) {
                
                
                if (host.presetName != null && host.presetName.mouseClicked(click,doubled)) {
                    host.setFocused(host.presetName);
                    return true;
                }
                if (host.presetName != null) host.presetName.setFocused(false);
                for (ButtonWidget modalButton : host.gradientModalButtons)
                    if (modalButton.mouseClicked(click,doubled)) return true;
                return true;
            }
            int i=host.sliderAt(click.x(),click.y());
            if(i>=0) {host.sliderDrag=i;host.updateSlider(i,click.x());return true;}
            if(host.isWorld(click.x(),click.y())) {host.setFocused(null);host.cameraController.capture(host.mc(),click);return true;}
        }
        if (host.gradientEditorOpen) return true;
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_RIGHT && host.isWorld(click.x(),click.y())) {
            host.setFocused(null);
            if(!TerrainMorphClient.paintBusy())TerrainMorphClient.startPaint(click.x(),click.y());
            return true;
        }
        return host.baseMouseClicked(click,doubled);
    }

    net.minecraft.util.math.Vec3d cameraForward() {
        org.joml.Vector3f forward=new org.joml.Vector3f(0,0,-1)
                .rotate(host.mc().gameRenderer.getCamera().getRotation());
        return new net.minecraft.util.math.Vec3d(forward.x(),forward.y(),forward.z());
    }

    boolean mouseScrolled(double mouseX,double mouseY,double horizontalAmount,double verticalAmount) {
        if(host.natureEnvironmentOpen || host.manualOpen || host.optionMenuKind!=null)return true;
        if(host.picker.mode!=null) {
            host.picker.scroll=Math.clamp(host.picker.scroll-(int)Math.signum(verticalAmount),0,host.maskMaxScroll());
            return true;
        }
        
        if(host.gradientEditorOpen){
            if(host.insideGradientPopup(mouseX,mouseY)){
                int next=Math.clamp(host.stopScroll-(int)Math.signum(verticalAmount),0,host.maxStopScroll());
                if(next!=host.stopScroll){host.stopScroll=next;host.refreshLayout();}
            }
            return true;
        }
        if(!host.isWorld(mouseX,mouseY)) {
            int amount=(int)Math.signum(verticalAmount);
            if(mouseX>=host.listX() && mouseX<host.toolX()-4){
                int next=Math.clamp(host.toolListScroll-amount*52,0,host.maxToolScroll());
                if(next!=host.toolListScroll){host.toolListScroll=next;host.refreshLayout();}return true;
            }
            if(mouseX>=host.toolX()-4 && mouseX<host.toolX()+host.toolW()+2){
                if(host.overGradientList(mouseX,mouseY) && verticalAmount!=0){
                    int next=Math.clamp(host.gradientListScroll-amount,0,host.maxGradientListScroll());
                if(next!=host.gradientListScroll){host.gradientListScroll=next;host.refreshLayout();}return true;
                }
                if(mouseY>=host.historyTop()){
                    host.operationScroll=Math.clamp(host.operationScroll-amount,0,Math.max(0,TerrainMorphScreen.OPERATIONS.size()-host.historyRows()));
                    return true;
                }
                if(mouseY>=host.toolSectionTop() && mouseY<host.toolSectionBottom()){
                    int next=Math.clamp(host.settingsScroll-amount*30,0,host.maxSettingsScroll());
                if(next!=host.settingsScroll){host.settingsScroll=next;host.refreshLayout();}
                }
                
                return true;
            }
            if(host.insideMaskSelectedList(mouseX,mouseY)) {
                host.maskSelectedScroll=Math.clamp(host.maskSelectedScroll-amount,0,host.maskSelectedMaxScroll());
                return true;
            }
            if(TerrainMorphScreen.SETTINGS.rightPanel.equals("help") && mouseX>=host.rx() && mouseX<host.rx()+host.pw()
                    && mouseY>=host.helpListTop()-20 && mouseY<=host.height-10) {
                int next=Math.clamp(host.helpScroll-(int)Math.signum(verticalAmount),0,host.maxHelpScroll());
                if(next!=host.helpScroll){host.helpScroll=next;host.refreshLayout();}return true;
            }
            if(host.gradientEditorOpen && host.insideGradientPopup(mouseX,mouseY)){
                int next=Math.clamp(host.stopScroll-(int)Math.signum(verticalAmount),0,host.maxStopScroll());
                if(next!=host.stopScroll){host.stopScroll=next;host.refreshLayout();}return true;
            }
            return host.baseMouseScrolled(mouseX,mouseY,horizontalAmount,verticalAmount);
        }
        if(host.mc()==null || host.mc().player==null)return true;
        if(verticalAmount==0)return true;
        if((host.controlDown() || host.altDown()) && !host.textInputActive() && !TerrainMorphScreen.biomeMode()) {
            if(TerrainMorphClient.paintingNow() || TerrainMorphClient.paintBusy())return true;
            EditorSettings settings=TerrainMorphScreen.SETTINGS;
            int step=(int)Math.signum(verticalAmount);
            boolean radius=host.controlDown();
            int old=radius?settings.radius:settings.strength;
            int value=radius?Math.clamp(old+step,1,16):Math.clamp(old+step*5,0,100);
            if(value!=old) {
                if(radius)settings.radius=value;
                else settings.strength=value;
                host.sendSlider(radius?1:2);
                TerrainMorphScreen.savePreferences();
            }
            return true;
        }
        BlockHitResult hit=TerrainMorphClient.pickAtCursor(host.mc(),mouseX,mouseY,TerrainMorphScreen.SETTINGS.reach);
        net.minecraft.util.math.Vec3d direction;
        net.minecraft.util.math.Vec3d cameraEye=EditorFreeCamera.eyePosition();
        if(cameraEye==null)return true;
        if(hit!=null)direction=hit.getPos().subtract(cameraEye);
        else direction=cameraForward();
        if(direction.lengthSquared()<0.0001)return true;
        
        
        
        double worldDistance=hit==null?0.0:direction.length();
        double stepSpeed=TerrainMorphScreen.SETTINGS.cameraStep*0.45+Math.min(3.0,worldDistance*0.045);
        double speed=Math.min(6.0,Math.abs(verticalAmount)*stepSpeed);
        net.minecraft.util.math.Vec3d velocity=direction.normalize().multiply(Math.signum(verticalAmount)*speed);
        EditorFreeCamera.move(velocity);
        return true;
    }

    void mouseMoved(double x,double y) {
        if(host.anyModalOpen()) return;
        if(!host.cameraController.dragging() && host.isWorld(x,y)) {host.lastWorldX=x;host.lastWorldY=y;}
        host.baseMouseMoved(x,y);
    }

    boolean mouseDragged(Click click,double dx,double dy) {
        if(host.picker.mode!=null) {
            if(host.picker.grab>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT)host.dragMaskScroll(click.y());
            return true;
        }
        if(host.natureEnvironmentOpen || host.manualOpen || host.optionMenuKind!=null)return true;
        if(host.heightMaskDrag>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            host.updateHeightMaskSlider(host.heightMaskDrag,click.x());return true;
        }
        if(host.toolScrollbarDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT){host.updateToolListScroll(click.y());return true;}
        if(host.settingsScrollbarDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT){host.updateSettingsScroll(click.y());return true;}
        if(host.recentScrollbarDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT){host.updateRecentScroll(click.x());return true;}
        if(host.stopReorderFrom>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            int row=Math.clamp((int)((click.y()-host.stopListY())/TerrainMorphScreen.STOP_ROW),0,host.visibleStopRows()-1);
            List<Integer> visible=host.visibleStops();
            int at=host.stopScroll+row;
            if(at>=0 && at<visible.size())host.stopReorderTo=visible.get(at);
            return true;
        }
        if(host.helpDrag>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            host.updateHsvControl(host.helpDrag,click.x(),click.y());
            return true;
        }
        if(host.softnessDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            host.updateGradientSoftness(click.x());return true;
        }
        if(host.weightDrag>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if(host.weightDragInline)host.changeWeightInline(host.weightDrag,click.x());
            else host.changeWeight(host.weightDrag,click.x());
            return true;
        }
        if(host.stopScrollbarDrag && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            host.updateStopScroll(click.y());return true;
        }
        if (host.gradientEditorOpen) return true;
        if(host.sliderDrag>=0 && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            host.updateSlider(host.sliderDrag,click.x());return true;
        }
        if(host.cameraController.dragging() && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            TerrainMorphClient.movePaintCursor(click.x(),click.y());
            return true;
        }
        return host.baseMouseDragged(click,dx,dy);
    }

    boolean mouseReleased(Click click) {
        if(host.picker.mode!=null && click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {host.picker.grab=-1;return true;}
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if(host.heightMaskDrag>=0) {host.completeHeightMaskSlider();return true;}
            if(host.toolScrollbarDrag || host.settingsScrollbarDrag || host.recentScrollbarDrag){
                host.toolScrollbarDrag=false;host.settingsScrollbarDrag=false;host.recentScrollbarDrag=false;return true;
            }
            if(host.stopReorderFrom>=0) {
                int from=host.stopReorderFrom,to=host.stopReorderTo;
                host.stopReorderFrom=-1;host.stopReorderTo=-1;
                if(from!=to) {
                    int delta=to-from;
                    host.moveGradientStop(from,delta);
                }
                return true;
            }
            if(host.helpDrag>=0){host.helpDrag=-1;host.refresh();return true;}
            if(host.softnessDrag) {
                host.softnessDrag=false;
                TerrainMorphScreen.SETTINGS.send("terrainfx gradient softness "+TerrainMorphScreen.SETTINGS.gradientSoftness);
                TerrainMorphScreen.savePreferences();
            }
            if(host.weightDrag>=0) {TerrainMorphScreen.SETTINGS.sendGradientWeights();TerrainMorphScreen.savePreferences();host.weightDrag=-1;host.weightDragInline=false;}
            host.stopScrollbarDrag=false;
            if(host.sliderDrag>=0) {host.sendSlider(host.sliderDrag);TerrainMorphScreen.savePreferences();}
            host.sliderDrag=-1;host.cameraController.release(host.mc());
        }
        if(click.button()==GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            long window=host.mc().getWindow().getHandle();
            if(GLFW.glfwGetWindowAttrib(window,GLFW.GLFW_FOCUSED)!=GLFW.GLFW_TRUE)
                TerrainMorphClient.cancelPaint();
            else TerrainMorphClient.stopPaint(click.x(),click.y());
        }
        if (host.anyModalOpen()) return true;
        return host.baseMouseReleased(click);
    }

    boolean keyPressed(KeyInput input) {
        boolean ctrl=(input.modifiers()&GLFW.GLFW_MOD_CONTROL)!=0;
        boolean alt=(input.modifiers()&GLFW.GLFW_MOD_ALT)!=0;
        boolean shift=(input.modifiers()&GLFW.GLFW_MOD_SHIFT)!=0;
        var history=ru.gravityforest.terrainmorph.core.HistoryAction.shortcut(input.key(),ctrl,shift);
        boolean typing=host.textInputActive() || (host.picker.mode!=null&&host.maskSearch!=null&&host.maskSearch.isFocused());
        if(history!=null&&!typing&&host.rebindAction==null){
            if(alt){
                if(history==ru.gravityforest.terrainmorph.core.HistoryAction.UNDO)host.undoPalette();else host.redoPalette();
            } else TerrainMorphClient.requestHistory(history);
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_F9 && host.controlDown()) {
            EditorRenderMetrics.toggle();
            if (!EditorRenderMetrics.isEnabled()) EditorGpuBlitTimer.close();
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_F10 && host.controlDown()) {
            EditorWorldViewportTarget.cycleRenderScale();
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_F8) {
            // The smaller 3D target is the default. Ctrl+F8 switches back
            // to the full-window fallback for visual and FPS comparisons.
            if (!host.controlDown()) return true;
            boolean enabled = !EditorWorldViewportTarget.isEnabled();
            EditorWorldViewportTarget.setEnabled(host.mc(), enabled);
            return true;
        }
        if(host.hsvEyedropperActive && input.key()==GLFW.GLFW_KEY_ESCAPE) {
            host.hsvEyedropperActive=false;host.refresh();return true;
        }
        if(host.optionMenuKind!=null){
            if(input.key()==GLFW.GLFW_KEY_ESCAPE){host.optionMenuKind=null;host.refreshLayout();}
            return true;
        }
        if(host.picker.mode!=null) {
            if(host.maskSearch!=null && host.maskSearch.isFocused() && input.key()!=GLFW.GLFW_KEY_ESCAPE)
                return host.maskSearch.keyPressed(input);
            if(input.key()==GLFW.GLFW_KEY_ESCAPE)host.closeMaskDialog();
            return true;
        }
        if (host.gradientEditorOpen) {
            if (input.key()==GLFW.GLFW_KEY_ESCAPE) {
                host.gradientEditorOpen=false;host.refreshLayout();return true;
            }
            if (host.presetName != null && host.presetName.isFocused()) return host.presetName.keyPressed(input);
            if (input.key()==GLFW.GLFW_KEY_DELETE && !host.multiSelectedStops.isEmpty())
                host.removeSelectedGradientStops();
            return true;
        }
        if (host.natureEnvironmentOpen) {
            if(input.key()==GLFW.GLFW_KEY_ESCAPE){host.natureEnvironmentOpen=false;host.refreshLayout();}
            return true;
        }
        if (host.manualOpen) {
            if(host.rebindAction!=null) {
                if(input.key()==GLFW.GLFW_KEY_ESCAPE){host.rebindAction=null;return true;}
                int next=input.key();
                if(next>='A' && next<='Z' && next!='G' && next!='I') {
                    boolean alreadyUsed=false;
                    for(String action:SHORTCUT_ACTIONS)
                        if(!action.equals(host.rebindAction) && shortcutKeys.get(action)==next)alreadyUsed=true;
                    if(alreadyUsed)host.rebindMessage="Эта клавиша уже занята. Выбери другую.";
                    else {shortcutKeys.put(host.rebindAction,next);host.rebindMessage="Сочетание сохранено.";
                        host.rebindAction=null;TerrainMorphScreen.savePreferences();}
                } else host.rebindMessage="Используй свободную букву A–Z (кроме G и I).";
                return true;
            }
            if (input.key()==GLFW.GLFW_KEY_ESCAPE) {
                host.manualOpen=false;host.manualToolIndex=-1;host.refreshLayout();
            }
            return true;
        }
        
        if (host.altDown() && !host.controlDown() && !host.textInputActive()) {
            int key=input.key();
            if(matchesShortcut("help",key)) {host.manualOpen=true;host.manualPage=0;return true;}
            if(matchesShortcut("nature",key)) {host.changeCategory("Природа");return true;}
            if(matchesShortcut("presets",key)) {
                TerrainMorphScreen.SETTINGS.rememberToolMaterials();TerrainMorphScreen.SETTINGS.category="Кисти";TerrainMorphScreen.SETTINGS.tool="gradient_brush";
                TerrainMorphScreen.SETTINGS.activateToolMaterials();TerrainMorphScreen.SETTINGS.syncToolMaterials();TerrainMorphScreen.SETTINGS.send("terrainfx studio gradient_brush");
                host.gradientEditorOpen=false;host.settingsScroll=0;host.refresh();return true;
            }
            if(matchesShortcut("color",key)) {host.manualOpen=true;host.manualPage=6;host.refreshLayout();return true;}
            if(matchesShortcut("import",key)) {host.cycleImportMode();host.refresh();return true;}
            if(matchesShortcut("preview",key)) {TerrainMorphScreen.SETTINGS.rightPanel="help";host.refresh();return true;}
            if(matchesShortcut("worldview",key)) {host.cycleWorldPreview();return true;}
            if(matchesShortcut("compare",key)) {host.toggleWorldComparison();return true;}
            if(matchesShortcut("sample",key)) {host.sampleNearbyPalette();return true;}
            if(matchesShortcut("balance",key)) {host.equalPaletteWeights();return true;}
            if(matchesShortcut("audit",key)) {host.manualOpen=true;host.manualPage=6;host.refreshLayout();return true;}
            if(matchesShortcut("pattern",key)) {
                if(TerrainMorphScreen.SETTINGS.category.equals("Природа")) {TerrainMorphScreen.SETTINGS.natureSeed=(TerrainMorphScreen.SETTINGS.natureSeed+1)%10000;
                    TerrainMorphScreen.SETTINGS.send("terrainfx nature seed "+TerrainMorphScreen.SETTINGS.natureSeed);TerrainMorphScreen.SETTINGS.rememberCurrentNatureProfile();host.refresh();}
                return true;
            }
        }
        
        
        
        if (input.key() == GLFW.GLFW_KEY_SPACE && !host.textInputActive()) return true;
        if(input.key()==GLFW.GLFW_KEY_B && !host.controlDown() && !host.textInputActive()) {
            host.sampleWorldBlock(); return true;
        }
        // History shortcuts are routed once, before modal handling.
        
        if (input.key() == GLFW.GLFW_KEY_I && !host.controlDown()
                && !host.textInputActive()) {
            TerrainMorphScreen.SETTINGS.invertCamera = !TerrainMorphScreen.SETTINGS.invertCamera;
            TerrainMorphScreen.savePreferences();
            return true;
        }
        if (input.key()==261  && !host.textInputActive() && !host.multiSelectedStops.isEmpty()) {
            host.removeSelectedGradientStops();return true;
        }
        if (input.key()==GLFW.GLFW_KEY_G && !host.textInputActive()) {host.close();return true;}
        if (input.key()==GLFW.GLFW_KEY_ESCAPE) {host.close();return true;}
        return host.baseKeyPressed(input);
    }

}
