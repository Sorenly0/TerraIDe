package ru.gravityforest.terrainmorph.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import ru.gravityforest.terrainmorph.PaintStrokePayload;
import ru.gravityforest.terrainmorph.PaintProgressPayload;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;

import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.lwjgl.glfw.GLFW;
import ru.gravityforest.terrainmorph.core.BrushStrokePath;
import ru.gravityforest.terrainmorph.core.PaintStrokeTransfer;


public final class TerrainMorphClient implements ClientModInitializer {
    private record QueuedStamp(BlockPos pos, Direction face) { }
    private static final KeyBinding.Category CATEGORY = KeyBinding.Category.create(Identifier.of("terrainmorph", "editor"));
    private static final KeyBinding MENU = KeyBindingHelper.registerKeyBinding(
            new KeyBinding("key.terrainmorph.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY));
    private ClientWorld lastWorld;
    private boolean synced, drawing, biomeStroke;
    private BlockPos previous;
    private Direction previousFace;
    private int ticks;
    private static boolean painting, pendingClick;
    private static double cursorX, cursorY;
    private final List<QueuedStamp> queuedStamps = new ArrayList<>();
    private List<QueuedStamp> outgoingStamps = List.of();
    private int outgoingStampIndex;
    private int streamedStampIndex;
    private double sampledScreenX = Double.NaN;
    private double sampledScreenY = Double.NaN;
    private long lastSampleTime;
    private boolean queuedLimitReached;
    public static boolean strokeQueueLimitReached() { return activeClient != null && activeClient.queuedLimitReached; }
    private static TerrainMorphClient activeClient;
    private static boolean applyingPaint;
    private static final ClientHistoryController HISTORY=new ClientHistoryController();
    private static int applyingPercent;
    private static int applyingBlocks;
    private static String paintNotice;
    private static long paintNoticeUntil;
    public static String paintNotice() {
        return System.nanoTime()<paintNoticeUntil ? paintNotice : null;
    }
    private static void capturePaintNotice(String raw) {
        if (!raw.contains("TerraIDE: ")) return;
        String plain=raw.replaceAll("§[0-9a-fk-orA-FK-OR]", "").trim();
        if (!plain.startsWith("TerraIDE: ")) return;
        String detail=plain.substring("TerraIDE: ".length());
        if (ru.gravityforest.terrainmorph.core.PaintNoticePolicy.showWarning(detail)) {
            // Keep a rejection visible in the editor, not just hidden in chat.
            paintNotice=detail;
            paintNoticeUntil=System.nanoTime()+10_000_000_000L;
        }
    }
    static boolean paintingNow() { return painting; }
    public static boolean paintBusy() { return applyingPaint||HISTORY.busy(); }
    public static boolean historyBusy(){return HISTORY.busy();}
    public static void requestHistory(ru.gravityforest.terrainmorph.core.HistoryAction action){
        finishBeforeHistory();
        HISTORY.request(MinecraftClient.getInstance(),action);
    }
    public static boolean paintProgressVisible() { return applyingPaint; }
    public static int paintPercent() { return applyingPercent; }
    public static int paintChangedBlocks() { return applyingBlocks; }
    private static void receiveProgress(PaintProgressPayload payload) {
        applyingPaint=payload.busy();
        applyingPercent=Math.clamp(payload.percent(),0,100);
        applyingBlocks=Math.max(0,payload.changedBlocks());
    }

    public static void startPaint(double x,double y) {
        if (paintBusy()) return;
        paintNotice=null;paintNoticeUntil=0L;
        cursorX=x;cursorY=y;painting=true;pendingClick=true;
        if (activeClient != null && !TerrainMorphScreen.biomeMode())
            activeClient.sampleBrushAt(MinecraftClient.getInstance(), x, y, true);
    }
    public static void movePaintCursor(double x,double y) {
        cursorX=x;cursorY=y;
        if (painting && activeClient != null && !TerrainMorphScreen.biomeMode())
            activeClient.sampleBrushAt(MinecraftClient.getInstance(), x, y, false);
    }
    public static void stopPaint() {
        stopPaint(cursorX,cursorY);
    }

    public static void stopPaint(double x,double y) {
        if(!painting)return;
        MinecraftClient client=MinecraftClient.getInstance();
        if(activeClient==null || client.world==null || client.world!=activeClient.lastWorld
                || client.player==null || client.player.networkHandler==null) {
            cancelPaint();
            return;
        }
        // The last drag callback may have been throttled. Sample the release
        // position before clearing painting, without raycasting a stationary click twice.
        if(!TerrainMorphScreen.biomeMode() && !activeClient.biomeStroke
                && (x!=activeClient.sampledScreenX || y!=activeClient.sampledScreenY))
            activeClient.sampleBrushAt(client,x,y,true);
        painting=false;
        if(!TerrainMorphScreen.biomeMode()) pendingClick=false;
        if(activeClient.drawing) activeClient.finish(client);
        else activeClient.resetSampling();
    }

    // Discard only an unreleased stroke. A released transfer may still be
    // draining outgoingStamps after the screen closes.
    static void cancelPaint() {
        painting=false;
        pendingClick=false;
        if(activeClient==null)return;
        MinecraftClient client=MinecraftClient.getInstance();
        if(activeClient.streamedStampIndex>0 && client.player!=null && client.player.networkHandler!=null)
            ClientPlayNetworking.send(new PaintStrokePayload(List.of(),false));
        activeClient.streamedStampIndex=0;
        activeClient.drawing=false;
        activeClient.biomeStroke=false;
        activeClient.previous=null;
        activeClient.previousFace=null;
        activeClient.queuedStamps.clear();
        activeClient.queuedLimitReached=false;
        activeClient.resetSampling();
        StrokeGhostPreview.clear();
    }
    
    public static void finishBeforeHistory() {
        stopPaint();
        pendingClick = false;
        StrokeGhostPreview.clear();
    }


    @Override public void onInitializeClient() {
        activeClient=this;
        ClientReceiveMessageEvents.ALLOW_GAME.register((message,overlay)-> {
            MinecraftClient client=MinecraftClient.getInstance();
            
            
            String raw=message.getString();
            // Ignore the obsolete no-op message from older servers, too.
            if(ru.gravityforest.terrainmorph.core.PaintNoticePolicy.silentNoOp(raw))return false;
            capturePaintNotice(raw);
            return !TerrainMorphScreen.captureOperationFeedback(raw);
        });
        TexturePaletteAnalyzer.loadSaved();
        TerrainMorphScreen.loadPreferences();
        ClientPlayNetworking.registerGlobalReceiver(PaintProgressPayload.ID,
                (payload,context)->context.client().execute(()->receiveProgress(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ru.gravityforest.terrainmorph.HistoryStatusPayload.ID,
                (payload,context)->context.client().execute(()->HISTORY.status(payload.busy())));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        WorldRenderEvents.AFTER_ENTITIES.register(BrushOverlayRenderer::render);
        
        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, target) ->
                !(MinecraftClient.getInstance().currentScreen instanceof TerrainMorphScreen));
    }
    public static BlockHitResult pickAtCursor(MinecraftClient client,double x,double y,int distance) {
        return CursorRaycaster.pick(client,x,y,distance);
    }
    private void tick(MinecraftClient client) {
        if (client.world != lastWorld) {
            // A released multi-tick upload may have already sent a prefix.
            if(outgoingStampIndex>0 && client.player!=null && client.player.networkHandler!=null)
                ClientPlayNetworking.send(new PaintStrokePayload(List.of(),false));
            cancelPaint();
            EditorWorldViewportTarget.release(client);
            EditorFreeCamera.deactivate(client);
            if(client.world==null)TerrainMorphScreen.resetSessionHistory();
            lastWorld = client.world; synced = false;
            applyingPaint=false;applyingPercent=0;applyingBlocks=0;HISTORY.reset();
            paintNotice=null;paintNoticeUntil=0L;
            outgoingStamps=List.of();outgoingStampIndex=0;
            BrushOverlayRenderer.clear();
        }
        if (client.player == null || client.world == null) return;
        // Finish uploading a long stroke even when the editor was closed after
        // mouse release. Only one transfer can be active for this client.
        flushOutgoingPaint();
        HISTORY.flush(client,applyingPaint||outgoingStampIndex<outgoingStamps.size());
        if (!synced && client.player.networkHandler != null) {
            TerrainMorphScreen.sync(client);synced=true;
        }
        while (MENU.wasPressed() && client.currentScreen == null) client.setScreen(new TerrainMorphScreen());
        
        if (!(client.currentScreen instanceof TerrainMorphScreen)) {
            if(painting || drawing || pendingClick || streamedStampIndex>0)cancelPaint();
            BrushOverlayRenderer.clear();
            return;
        }
        
        double scale=client.getWindow().getScaleFactor();
        double x=client.mouse.getX()/scale;
        double y=client.mouse.getY()/scale;
        BlockHitResult preview=pickAtCursor(client,x,y,TerrainMorphScreen.reach());
        if(preview!=null) BrushOverlayRenderer.sample(client,preview,painting);
        else BrushOverlayRenderer.clearHover();
        if(!painting) {
            if(drawing)finish(client);
            resetSampling();
            if(pendingClick) {
                pendingClick=false;
                if(!paintBusy() && TerrainMorphScreen.biomeMode()) {
                    BlockHitResult hit=pickAtCursor(client,cursorX,cursorY,TerrainMorphScreen.reach());
                    if(hit!=null)sendBiomeStamp(client,hit);
                }
            }
            return;
        }
        pendingClick=false;
        if(applyingPaint)return;

        if(TerrainMorphScreen.biomeMode()) {
            if(!drawing) {
                drawing=true;biomeStroke=true;previous=null;ticks=0;
            }
            ticks++;
            if(previous!=null && ticks%5!=0)return;
            BlockHitResult hit=preview;
            if(hit!=null) {
                BlockPos pos=hit.getBlockPos();
                int threshold=Math.max(4,TerrainMorphScreen.radius()/2);
                if(previous==null || Math.abs(previous.getX()-pos.getX())>=threshold
                        || Math.abs(previous.getY()-pos.getY())>=threshold
                        || Math.abs(previous.getZ()-pos.getZ())>=threshold) {
                    sendBiomeStamp(client,hit);
                    previous=pos;
                }
            }
            return;
        }
        // Mouse drag callbacks sample much faster than the 20 Hz client tick.
        // This tick also catches free-camera movement while the cursor stands still.
        // The hover ray already includes camera motion for a stationary cursor.
        if(cursorX==x && cursorY==y && sampledScreenX==x && sampledScreenY==y) {
            if(preview==null)separatePath();
            else captureStamp(client,preview);
        } else sampleBrushAt(client, cursorX, cursorY, true);
        streamCompletedChunks();
    }

    private void resetSampling() {
        sampledScreenX=Double.NaN;
        sampledScreenY=Double.NaN;
        lastSampleTime=0;
    }

    private void sampleBrushAt(MinecraftClient client,double x,double y,boolean forced) {
        if(applyingPaint || !painting || TerrainMorphScreen.biomeMode() || client.world==null
                || !(client.currentScreen instanceof TerrainMorphScreen))return;
        long now=System.nanoTime();
        if(!forced && !BrushDragSampling.shouldSample(lastSampleTime,now))return;
        double fromX=Double.isFinite(sampledScreenX)?sampledScreenX:x;
        double fromY=Double.isFinite(sampledScreenY)?sampledScreenY:y;
        int steps=BrushDragSampling.steps(fromX,fromY,x,y);
        int width=client.getWindow().getScaledWidth();
        int height=client.getWindow().getScaledHeight();
        for(int i=1;i<=steps;i++) {
            double t=i/(double)steps;
            double sx=fromX+(x-fromX)*t;
            double sy=fromY+(y-fromY)*t;
            if(!EditorLayout.overWorld(sx,sy,width,height)) {
                separatePath();
                continue;
            }
            BlockHitResult hit=pickAtCursor(client,sx,sy,TerrainMorphScreen.reach());
            if(hit==null) {
                separatePath();
                continue;
            }
            captureStamp(client,hit);
        }
        sampledScreenX=x;
        sampledScreenY=y;
        lastSampleTime=now;
    }

    private void separatePath() {
        previous=null;
        previousFace=null;
        StrokeGhostPreview.breakPath();
    }

    private void captureStamp(MinecraftClient client,BlockHitResult hit) {
        BlockPos pos=hit.getBlockPos();
        Direction face=hit.getSide();
        if(previous!=null && previous.equals(pos) && previousFace==face)return;
        if(!drawing) {
            drawing=true;
            biomeStroke=false;
            previous=null;
            previousFace=null;
            queuedStamps.clear();
            queuedLimitReached=false;
            StrokeGhostPreview.clear();
        }
        boolean continuous=previous!=null && previousFace==face
                && BrushStrokePath.connect(previous.getX(),previous.getY(),previous.getZ(),
                        pos.getX(),pos.getY(),pos.getZ(),TerrainMorphScreen.radius());
        if(!continuous)StrokeGhostPreview.breakPath();
        BlockPos from=continuous?previous:pos;
        int dx=pos.getX()-from.getX();
        int dy=pos.getY()-from.getY();
        int dz=pos.getZ()-from.getZ();
        int count=Math.max(1,Math.max(Math.abs(dx),Math.max(Math.abs(dy),Math.abs(dz))));
        for(int step=1;step<=count;step++) {
            if(queuedStamps.size()>=PaintStrokeTransfer.MAX_STAMPS) {
                queuedLimitReached=true;
                break;
            }
            double t=step/(double)count;
            BlockPos next=new BlockPos(
                    (int)Math.round(from.getX()+dx*t),
                    (int)Math.round(from.getY()+dy*t),
                    (int)Math.round(from.getZ()+dz*t));
            if(!queuedStamps.isEmpty()) {
                QueuedStamp last=queuedStamps.get(queuedStamps.size()-1);
                if(last.pos().equals(next) && last.face()==face)continue;
            }
            StrokeGhostPreview.append(client.world,next,face);
            queuedStamps.add(new QueuedStamp(next.toImmutable(),face));
        }
        // Progress through the physical surface even when the visual preview
        // reaches its bounded memory budget. No jumps are painted through air.
        previous=pos;
        previousFace=face;
        pendingClick=false;
    }

    private static void sendBiomeStamp(MinecraftClient client,BlockHitResult hit) {
        BlockPos pos=hit.getBlockPos();
        TerrainMorphScreen.biomeRequested();
        send(client,"terrainfx biome-paint "+pos.getX()+" "+pos.getY()+" "+pos.getZ()
                +" "+hit.getSide().name().toLowerCase(java.util.Locale.ROOT)
                +" "+TerrainMorphScreen.biome());
    }

    /** Send bounded path segments during dragging, without changing the world.
     *  The server waits for the final release packet before applying anything. */
    private void streamCompletedChunks() {
        if(!drawing || biomeStroke || applyingPaint)return;
        if(streamedStampIndex>=queuedStamps.size())return;
        // Validate even short fragments while their original camera position
        // is still nearby. Waiting for 512 stamps can span a long flight.
        EditorFreeCamera.syncForStrokeUpload();
        int sent=0;
        while(sent<PaintStrokeTransfer.MAX_PACKETS_PER_FLUSH) {
            int end=ru.gravityforest.terrainmorph.core.StrokeUploadPlan.nextAvailableChunkEnd(
                    streamedStampIndex,queuedStamps.size());
            if(end==streamedStampIndex)break;
            List<PaintStrokePayload.Stamp> segment=new ArrayList<>(end-streamedStampIndex);
            for(int i=streamedStampIndex;i<end;i++) {
                QueuedStamp stamp=queuedStamps.get(i);
                segment.add(new PaintStrokePayload.Stamp(stamp.pos(),stamp.face()));
            }
            ClientPlayNetworking.send(new PaintStrokePayload(segment,false));
            streamedStampIndex=end;
            sent++;
        }
    }

    private void finish(MinecraftClient client) {
        if (drawing && !biomeStroke && !queuedStamps.isEmpty() && !applyingPaint) {
            // One camera synchronization followed by bounded binary packets,
            // instead of thousands of Brigadier/chat commands on mouse release.
            EditorFreeCamera.syncBeforeBrush();
            applyingPaint=true;
            applyingPercent=0;
            applyingBlocks=0;
            
            outgoingStamps=List.copyOf(queuedStamps.subList(streamedStampIndex,queuedStamps.size()));
            outgoingStampIndex=0;
            if(outgoingStamps.isEmpty()) {
                // An exact multiple of CHUNK_SIZE may already be uploaded.
                ClientPlayNetworking.send(new PaintStrokePayload(List.of(),true));
            } else flushOutgoingPaint();
        }
        queuedStamps.clear();queuedLimitReached=false;streamedStampIndex=0;
        resetSampling();
        StrokeGhostPreview.clear();
        drawing=false;biomeStroke=false;previous=null;previousFace=null;
    }
    private void flushOutgoingPaint() {
        if(outgoingStampIndex>=outgoingStamps.size())return;
        int sent=0;
        int size=outgoingStamps.size();
        while(outgoingStampIndex<size && sent<PaintStrokeTransfer.MAX_PACKETS_PER_FLUSH) {
            int end=PaintStrokeTransfer.chunkEnd(outgoingStampIndex,size);
            List<PaintStrokePayload.Stamp> segment=new ArrayList<>(end-outgoingStampIndex);
            for(int i=outgoingStampIndex;i<end;i++) {
                QueuedStamp stamp=outgoingStamps.get(i);
                segment.add(new PaintStrokePayload.Stamp(stamp.pos(),stamp.face()));
            }
            ClientPlayNetworking.send(new PaintStrokePayload(segment,end==size));
            outgoingStampIndex=end;
            sent++;
        }
        if(outgoingStampIndex>=size) {
            outgoingStamps=List.of();
            outgoingStampIndex=0;
        }
    }

    static void send(MinecraftClient client, String command) {
        if (command.startsWith("terrainfx stamp") || command.startsWith("terrainfx biome-paint"))
            EditorFreeCamera.syncBeforeBrush();
        if (client.player!=null && client.player.networkHandler!=null)client.player.networkHandler.sendChatCommand(command);
    }
}
