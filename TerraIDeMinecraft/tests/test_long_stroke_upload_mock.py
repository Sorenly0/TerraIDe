"""Compile the real upload/finish/intake methods with lightweight Minecraft stubs.
No Minecraft world is mutated here; tests cover transfer and scheduling wiring.
"""
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / 'src/main/java/ru/gravityforest/terrainmorph'
server = (SRC / 'PaintScheduler.java').read_text(encoding='utf-8')
client = (SRC / 'client/TerrainMorphClient.java').read_text(encoding='utf-8')
screen = (SRC / 'client/TerrainMorphScreen.java').read_text(encoding='utf-8')
import re
on_close = re.search(r'TerrainMorphClient\.(\w+)\(\);',screen.split('void removed()')[1]).group(1)
controls = client[client.index('    public static void startPaint('):client.index('    public static void finishBeforeHistory()')]

# Extract the actual methods, not a separately reimplemented copy of the protocol.
intake = server[server.index('    void receivePaintChunk('):server.index('    /** Available shared tick budget')]
scheduler = server[server.index('    private int paintStarvedTicks;'):server.index('    private void processPaintJobs(MinecraftServer server,long deadline)')]
upload = client[client.index('    private void streamCompletedChunks()'):client.index('    static void send(MinecraftClient client, String command)')]

harness = r'''
import java.util.*;
import ru.gravityforest.terrainmorph.core.*;
public final class LongStrokeUploadMockTest {
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    static final int MAX_REACH=768;
    static final LongStrokeUploadMockTest TEST=new LongStrokeUploadMockTest();
    final Object catalog=new Object();
    static final Map<UUID,PendingPaintStroke<PaintStrokePayload.Stamp,String>> INCOMING_STROKES=new HashMap<>();
    static final Map<UUID,PaintJob> ACTIVE_PAINT_JOBS=new HashMap<>();
    static long paintTickStartedNs;
    static int normalSlices,rescueSlices;
    static class MinecraftServer {}
    static final MinecraftServer SERVER=new MinecraftServer();
    record BlockPos(int x,int y,int z){int getX(){return x;}int getY(){return y;}int getZ(){return z;}}
    record PaintStrokePayload(List<Stamp> stamps,boolean finalChunk){record Stamp(BlockPos pos,int face){}}
    static class World {
        String key="overworld";String getRegistryKey(){return key;}
        int getBottomY(){return -64;}int getTopYInclusive(){return 319;}
    }
    static class Eye {double x,y=65.5,z=.5;}
    static class ServerCommandSource {boolean permitted=true;boolean hasPermissionLevel(int n){return permitted;}}
    static class ServerPlayerEntity {
        final UUID id=UUID.randomUUID();final World world=new World();final Eye eye=new Eye();
        final ServerCommandSource source=new ServerCommandSource();final List<String> messages=new ArrayList<>();
        final Object networkHandler=new Object();
        boolean busy;int progress;
        UUID getUuid(){return id;}World getEntityWorld(){return world;}Eye getEyePos(){return eye;}
        ServerCommandSource getCommandSource(){return source;}
        void sendMessage(Text text,boolean overlay){messages.add(text.value);}
    }
    record Text(String value){static Text literal(String value){return new Text(value);}}
    static class TerrainBrushSettings {String studioTool="single_brush";TerrainBrushSettings snapshot(){return this;}}
    static class MaterialCandidate {}
    static class TerrainEditingSessions {static void clearGradient(UUID id){}}
    static class PaintJob {
        final List<PaintStrokePayload.Stamp> stamps;final Object singleBrush=new Object();
        PaintJob(ServerPlayerEntity p,List<PaintStrokePayload.Stamp> stamps,TerrainBrushSettings s,List<MaterialCandidate> m,long ns){this.stamps=List.copyOf(stamps);}
    }
    static boolean editorBusy(UUID id){return PLAYER.busy || ACTIVE_PAINT_JOBS.containsKey(id);}
    static boolean historyPending(UUID id){return false;}
    static TerrainBrushSettings settings(ServerCommandSource s){return new TerrainBrushSettings();}
    static boolean ensureCatalog(ServerCommandSource s){return true;}
    static List<MaterialCandidate> candidates(Object c,World w,TerrainBrushSettings s,int face){return List.of(new MaterialCandidate());}
    static void sendPaintProgress(ServerPlayerEntity p,int percent,boolean busy,int changed){p.progress=percent;}
    static void processPaintJobs(MinecraftServer server,long deadline){normalSlices++;}
    static void processPaintJobs(MinecraftServer server,long deadline,boolean rescue){if(rescue)rescueSlices++;else normalSlices++;}
    static final ServerPlayerEntity PLAYER=new ServerPlayerEntity();
    static final MinecraftClient CLIENT=new MinecraftClient();
    static class MinecraftClient {
        static MinecraftClient getInstance(){return CLIENT;}
        final ServerPlayerEntity player=PLAYER;
        final World world=PLAYER.world;
    }
    static class TerrainMorphScreen {static boolean biomeMode(){return false;}}
    static class EditorFreeCamera {
        static void syncForStrokeUpload(){}
        static void syncBeforeBrush(){}
    }
    static class StrokeGhostPreview {static void clear(){}}
    static class ClientPlayNetworking {
        static int finals,packets;
        static void send(PaintStrokePayload payload){
            packets++;if(payload.finalChunk())finals++;
            TEST.receivePaintChunk(SERVER,PLAYER,payload);
        }
    }
    static class ClientHarness {
        static ClientHarness activeClient;
        static boolean painting,pendingClick;
        static String paintNotice;
        static long paintNoticeUntil;
        static double cursorX,cursorY;
        double sampledScreenX,sampledScreenY;
        final World lastWorld=CLIENT.world;
        static boolean paintBusy(){return activeClient.applyingPaint;}
        void sampleBrushAt(MinecraftClient client,double x,double y,boolean forced){
            if(!forced || !painting)return; // A drag event inside the 12 ms throttle.
            if(!drawing){drawing=true;queuedStamps.clear();}
            sampledScreenX=x;sampledScreenY=y;pendingClick=false;
            queuedStamps.add(new QueuedStamp(new BlockPos((int)x,64,0),1));
        }
        void closeEditor(){'''+on_close+r'''();}
'''+controls+r'''
        record QueuedStamp(BlockPos pos,int face){}
        boolean drawing=true,biomeStroke,applyingPaint,queuedLimitReached;
        int applyingPercent,applyingBlocks,streamedStampIndex,outgoingStampIndex;
        BlockPos previous;Integer previousFace;
        final List<QueuedStamp> queuedStamps=new ArrayList<>();
        List<QueuedStamp> outgoingStamps=List.of();
        void resetSampling(){}
'''+upload+r'''
    }
'''+intake+scheduler+r'''
    public static void main(String[] args){TEST.run();}
    void run(){
        ClientHarness client=new ClientHarness();
        for(int tick=0;tick<200;tick++){
            PLAYER.eye.x=tick*20+20.5;
            for(int x=tick*20;x<tick*20+20;x++)client.queuedStamps.add(new ClientHarness.QueuedStamp(new BlockPos(x,64,0),1));
            client.streamCompletedChunks();
            check(!ACTIVE_PAINT_JOBS.containsKey(PLAYER.id),"applied before release");
            check(client.streamedStampIndex==(tick+1)*20,"partial upload lost points");
        }
        client.finish(CLIENT);
        PaintJob job=ACTIVE_PAINT_JOBS.get(PLAYER.id);
        check(job!=null && job.stamps.size()==4000,"long stroke not committed");
        check(ClientPlayNetworking.packets==201 && ClientPlayNetworking.finals==1,"exact final packet");
        for(int i=0;i<4000;i++)check(job.stamps.get(i).pos().x()==i,"order changed");
        check(INCOMING_STROKES.isEmpty(),"upload not released");
        // Default reserve gives a normal slice every tick. With the reserve
        // disabled, a fully overloaded server needs one rescue every eight.
        paintStarvedTicks=0;rescueSlices=0;normalSlices=0;
        for(int i=0;i<8;i++) {paintTickStartedNs=System.nanoTime()-100_000_000L;tickPaintJobs(SERVER);}
        if(PaintTickBudget.RESERVED_PAINT_MS==0)
            check(rescueSlices==1 && normalSlices==0,"starvation rescue not called");
        else check(rescueSlices==0 && normalSlices==8,"reserved budget unused");
        ACTIVE_PAINT_JOBS.clear();
        // Valid points remain even when an out-of-range point is present.
        PLAYER.eye.x=.5;
        var a=new PaintStrokePayload.Stamp(new BlockPos(0,64,0),1);
        var b=new PaintStrokePayload.Stamp(new BlockPos(5000,64,0),1);
        var c=new PaintStrokePayload.Stamp(new BlockPos(2,64,0),1);
        receivePaintChunk(SERVER,PLAYER,new PaintStrokePayload(List.of(a,b),false));
        receivePaintChunk(SERVER,PLAYER,new PaintStrokePayload(List.of(c),true));
        check(ACTIVE_PAINT_JOBS.get(PLAYER.id).stamps.equals(List.of(a,c)),"invalid point erased good points");
        check(!PLAYER.messages.isEmpty(),"missing rejection feedback");
        ACTIVE_PAINT_JOBS.clear();
        // An invalidated prefix must not commit as a later independent tail.
        receivePaintChunk(SERVER,PLAYER,new PaintStrokePayload(List.of(a),false));
        PLAYER.world.key="nether";
        receivePaintChunk(SERVER,PLAYER,new PaintStrokePayload(List.of(c),true));
        check(ACTIVE_PAINT_JOBS.isEmpty() && INCOMING_STROKES.isEmpty(),"cross-world commit");
        PLAYER.world.key="overworld";
        receivePaintChunk(SERVER,PLAYER,new PaintStrokePayload(List.of(a),false));
        receivePaintChunk(SERVER,PLAYER,new PaintStrokePayload(List.of(),false));
        check(INCOMING_STROKES.isEmpty(),"explicit cancel did not clear");
        ClientHarness.activeClient=client;
        client.applyingPaint=false;
        client.startPaint(1,1);
        client.streamCompletedChunks();
        client.closeEditor();
        boolean cancelled=ACTIVE_PAINT_JOBS.isEmpty() && INCOMING_STROKES.isEmpty();
        ACTIVE_PAINT_JOBS.clear();
        client.applyingPaint=false;
        client.startPaint(2,1);
        client.movePaintCursor(3,1);
        client.stopPaint();
        var release=ACTIVE_PAINT_JOBS.get(PLAYER.id).stamps;
        boolean lastPoint=release.getLast().pos().x()==3;
        check(cancelled && lastPoint,"closed without commit="+cancelled+", last drag point="+lastPoint);
        ACTIVE_PAINT_JOBS.clear();
        client.applyingPaint=false;
        client.startPaint(4,1);
        client.stopPaint(7,1);
        check(ACTIVE_PAINT_JOBS.get(PLAYER.id).stamps.getLast().pos().x()==7,"release position ignored");
        ACTIVE_PAINT_JOBS.clear();
        client.applyingPaint=false;
        client.startPaint(4,1);
        for(int i=1;i<20000;i++)client.queuedStamps.add(new ClientHarness.QueuedStamp(new BlockPos(i%200,64,0),1));
        client.stopPaint();
        check(client.outgoingStampIndex>0 && ACTIVE_PAINT_JOBS.isEmpty(),"expected a pending suffix");
        client.closeEditor();
        client.flushOutgoingPaint();
        check(ACTIVE_PAINT_JOBS.get(PLAYER.id).stamps.size()==20000,"closed editor lost released stroke");
        ACTIVE_PAINT_JOBS.clear();
        PLAYER.source.permitted=false;
        receivePaintChunk(SERVER,PLAYER,new PaintStrokePayload(List.of(a),true));
        check(ACTIVE_PAINT_JOBS.isEmpty(),"permission bypass");
        System.out.println("LongStrokeUploadMockTest passed: actual client upload + server intake, 4000 ordered points, rescue, cancellation and permission checks");
    }
}
'''
with tempfile.TemporaryDirectory() as directory:
    d=Path(directory)
    f=d/'LongStrokeUploadMockTest.java';f.write_text(harness,encoding='utf-8')
    sources=[str(SRC/'core'/n) for n in ('PendingPaintStroke.java','PaintStrokeTransfer.java','StrokeUploadPlan.java','PaintTickBudget.java')]
    subprocess.run(['javac','-encoding','UTF-8','-d',str(d),*sources,str(f)],check=True)
    subprocess.run(['java','-ea','-cp',str(d),'LongStrokeUploadMockTest'],check=True)
    subprocess.run(['java','-ea','-Dterraide.paint.reserveMs=0','-cp',str(d),'LongStrokeUploadMockTest'],check=True)
