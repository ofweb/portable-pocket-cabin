package dev.portablepocketcabin;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import static dev.portablepocketcabin.WindowScene.*;

/** A client requests wall bits only. The server owns every exterior coordinate and session lifetime. */
final class WindowNetwork {
	record Watch(int session,int mask) implements CustomPacketPayload {
		static final Type<Watch> TYPE=new Type<>(PortablePocketCabin.id("window_watch_v2"));
		static final StreamCodec<RegistryFriendlyByteBuf,Watch> CODEC=StreamCodec.of(
			(b,p)->{ b.writeInt(p.session); b.writeByte(p.mask); }, b->new Watch(b.readInt(),b.readUnsignedByte()));
		public Type<Watch> type() { return TYPE; }
	}
	record Layout(int session,List<Opening> openings) implements CustomPacketPayload {
		static final Type<Layout> TYPE=new Type<>(PortablePocketCabin.id("window_layout_v2"));
		static final StreamCodec<RegistryFriendlyByteBuf,Layout> CODEC=StreamCodec.of((b,p)->{
			b.writeInt(p.session);
			b.writeByte(p.openings.size());
			for (var o:p.openings) {
				b.writeByte(o.id()); b.writeBlockPos(o.lower()); b.writeByte(o.tier());
			}
		},b->{
			int session=b.readInt(),count=b.readUnsignedByte();
			if (count>6) throw new IllegalArgumentException("Invalid window count");
			var windows=new ArrayList<Opening>();
			for (int i=0;i<count;i++) {
				var o=new Opening(b.readUnsignedByte(),b.readBlockPos(),b.readUnsignedByte());
				if (o.id()>=6 || o.tier()<1 || o.tier()>6) throw new IllegalArgumentException("Invalid pane");
				windows.add(o);
			}
			return new Layout(session,List.copyOf(windows));
		});
		public Type<Layout> type() { return TYPE; }
	}

	// Reliable ordered delivery lets the client retain unchanged portions of the terrain.
	record Frame(int session,int wall,Direction forward,int sky,int chunks,int dimension,Weather weather,
		int prefix,int suffix,List<Draw> changed,List<Animal> animals) implements CustomPacketPayload {
		static final Type<Frame> TYPE=new Type<>(PortablePocketCabin.id("window_frame_v2"));
		public Type<Frame> type() { return TYPE; }
		static Frame between(int session,int wall,Scene old,Scene next) {
			if (next==null) return new Frame(session,wall,Direction.NORTH,0,0,0,null,0,0,List.of(),List.of());
			var a=old==null ? List.<Draw>of() : old.draws();
			var b=next.draws();
			int common=Math.min(a.size(),b.size()),i=0,j=0;
			while (i<common && a.get(i).equals(b.get(i))) i++;
			while (i+j<common && a.get(a.size()-1-j).equals(b.get(b.size()-1-j))) j++;
			return new Frame(session,wall,next.forward(),next.sky(),next.chunks(),next.dimension(),
				old!=null && next.weather().equals(old.weather()) ? null : next.weather(),
				i,j,List.copyOf(b.subList(i,b.size()-j)),next.animals());
		}
		Scene apply(Scene old) {
			if (chunks==0) return null;
			var before=old==null ? List.<Draw>of() : old.draws();
			if (prefix+suffix>before.size()) throw new IllegalStateException("Window update without baseline");
			List<Draw> draws=before;
			if (prefix!=before.size() || !changed.isEmpty()) {
				var copy=new ArrayList<>(before.subList(0,prefix));
				copy.addAll(changed);
				copy.addAll(before.subList(before.size()-suffix,before.size()));
				draws=List.copyOf(copy);
			}
			if (old==null && weather==null) throw new IllegalStateException("Missing initial weather");
			return new Scene(forward,draws,animals,sky,chunks,dimension,weather==null ? old.weather() : weather);
		}
		static final StreamCodec<RegistryFriendlyByteBuf,Frame> CODEC=StreamCodec.of((b,p)->{
			b.writeInt(p.session); b.writeByte(p.wall); b.writeEnum(p.forward);
			b.writeByte(p.sky); b.writeByte(p.chunks); b.writeByte(p.dimension);
			b.writeBoolean(p.weather!=null);
			if (p.weather!=null) {
				b.writeEnum(p.weather.profile());
				b.writeByte(p.weather.columns().size());
				for (var column:p.weather.columns()) b.writeShort(column.packed());
			}
			b.writeShort(p.prefix); b.writeShort(p.suffix); b.writeShort(p.changed.size());
			for (var d:p.changed) {
				b.writeVarInt(Block.getId(d.state()));
				b.writeInt(d.key() | d.faces()<<18 | d.light()<<24);
			}
			b.writeByte(p.animals.size());
			for (var a:p.animals) {
				b.writeFloat((float)a.position().x); b.writeFloat((float)a.position().y); b.writeFloat((float)a.position().z);
				a.appearance().write(b);
				b.writeBoolean(a.baby()); b.writeFloat(a.body()); b.writeFloat(a.head()); b.writeFloat(a.pitch());
				b.writeFloat(a.stride()); b.writeFloat(a.speed());
			}
		},b->{
			int session=b.readInt(),wall=b.readUnsignedByte();
			var forward=b.readEnum(Direction.class);
			int sky=b.readUnsignedByte(),chunks=b.readUnsignedByte(),dimension=b.readUnsignedByte();
			Weather weather=null;
			if (b.readBoolean()) {
				var profile=b.readEnum(CabinWindows.Profile.class);
				int length=b.readUnsignedByte();
				if (length>84) throw new IllegalArgumentException("Invalid precipitation count");
				var columns=new ArrayList<Column>();
				for (int i=0;i<length;i++) columns.add(Column.unpack(b.readUnsignedShort()));
				weather=new Weather(profile,columns);
			}
			int prefix=b.readUnsignedShort(),suffix=b.readUnsignedShort(),size=b.readUnsignedShort();
			if (wall>2 || prefix+suffix+size>2048) throw new IllegalArgumentException("Invalid window geometry");
			var changed=new ArrayList<Draw>(size);
			for (int i=0;i<size;i++) {
				var state=Block.stateById(b.readVarInt());
				int v=b.readInt();
				changed.add(new Draw(state,((v>>12)&63)-32,((v>>6)&63)-32,(v&63)-32,(v>>18)&63,(v>>24)&15));
			}
			int count=b.readUnsignedByte();
			if (count>8) throw new IllegalArgumentException("Invalid window animals");
			var animals=new ArrayList<Animal>();
			for (int i=0;i<count;i++) animals.add(new Animal(new Vec3(b.readFloat(),b.readFloat(),b.readFloat()),
				WindowCreatures.read(b),b.readBoolean(),b.readFloat(),b.readFloat(),b.readFloat(),b.readFloat(),b.readFloat()));
			return new Frame(session,wall,forward,sky,chunks,dimension,weather,prefix,suffix,List.copyOf(changed),List.copyOf(animals));
		});
	}

	private static final Map<ServerPlayer,Viewer> viewers=new IdentityHashMap<>();
	private static int sequence;
	private record Key(UUID cabin,CabinExterior exterior,int size,CabinWindowState windows,long generation) {}
	private record Sample(CabinExterior exterior,int wall) {}
	private static final class Viewer {
		final Key key;
		final Layout layout;
		final Scene[] previous=new Scene[3];
		int allowed, requested, expires;
		Viewer(Key key,CabinRecord c) {
			this.key=key;
			layout=new Layout(++sequence,openings(c));
			for (var o:layout.openings) allowed|=1<<o.wall();
		}
	}
	static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Watch.TYPE,Watch.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Layout.TYPE,Layout.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Frame.TYPE,Frame.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Watch.TYPE,(watch,ctx)->{
			var v=viewers.get(ctx.player());
			if (v!=null && v.layout.session==watch.session) {
				v.requested=watch.mask & v.allowed;
				v.expires=ctx.player().level().getServer().getTickCount()+15;
			}
		});
		if (Boolean.parseBoolean(System.getProperty("ppc.liveWindow","true")))
			ServerTickEvents.END_SERVER_TICK.register(WindowNetwork::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(s->viewers.clear());
	}
	private static CabinRecord cabin(MinecraftServer server,ServerPlayer p) {
		if (p.level().dimension()!=PocketDimension.LEVEL_KEY || p.isSpectator() || !p.isAlive()) return null;
		var cell=PocketDimension.cellIndexAt(p.blockPosition());
		var c=cell.isEmpty()?null:CabinRegistry.get(server).findByCell(cell.getAsLong()).orElse(null);
		if (c==null || !CabinSimulation.shouldSimulate(c) || c.exterior().isEmpty() || c.upgrades().windows().windows().isEmpty()) return null;
		if (!c.isHousehold(p.getUUID()) && CabinOccupancyData.get(server).find(p.getUUID()).filter(s->
			s.cabinId().equals(c.uuid()) && s.packedItemGeneration()==c.packedItemGeneration()).isEmpty()) return null;
		return PocketDimension.isWithinUsable(c.cellIndex(),c.progression().generalSize(),p.blockPosition()) ? c : null;
	}
	/** Read a moving mob from a wall already displayed to a viewer. No subscription or scene extraction. */
	static Vec3 movingOutside(CabinRecord cabin, int wall) {
		for (var v : viewers.values()) {
			if (!v.key.cabin.equals(cabin.uuid()) || v.key.generation != cabin.packedItemGeneration()
				|| (v.requested & (1 << wall)) == 0 || v.previous[wall] == null) continue;
			return movingAnimal(v.previous[wall]);
		}
		return null;
	}

	static Vec3 movingAnimal(Scene scene) {
		for (var animal : scene.animals())
			if (animal.speed() > .05f) return animal.position();
		return null;
	}

	private static void tick(MinecraftServer server) {
		var players=server.getPlayerList().getPlayers();
		viewers.keySet().removeIf(p->!players.contains(p));
		int tick=server.getTickCount();
		var samples=new HashMap<Sample,Optional<Scene>>();
		for (var p:players) {
			var v=viewers.get(p);
			var c=cabin(server,p);
			if (c==null) {
				if (viewers.remove(p)!=null) ServerPlayNetworking.send(p,new Layout(++sequence,List.of()));
				continue;
			}
			var key=new Key(c.uuid(),c.exterior().orElseThrow(),c.progression().generalSize(),c.upgrades().windows(),c.packedItemGeneration());
			if (v==null || !v.key.equals(key)) {
				if (!ServerPlayNetworking.canSend(p,Layout.TYPE)) continue;
				v=new Viewer(key,c);
				viewers.put(p,v);
				ServerPlayNetworking.send(p,v.layout);
			}
			if (tick>=v.expires) v.requested=0;
			for (int wall=0;wall<3;wall++) {
				Scene scene=null;
				if ((v.requested & (1<<wall))!=0) {
					if ((tick+wall)%4!=0) continue;
					var sample=new Sample(key.exterior,wall);
					scene=samples.computeIfAbsent(sample,s->{
						var level=server.getLevel(s.exterior.dimension());
						if (level==null) return Optional.empty();
						long start=System.nanoTime();
						var value=extract(level,s.exterior,s.wall);
						sampleTime+=System.nanoTime()-start;
						sampleCount++;
						return Optional.ofNullable(value);
					}).orElse(null);
				}
				if (Objects.equals(scene,v.previous[wall])) continue;
				ServerPlayNetworking.send(p,Frame.between(v.layout.session,wall,v.previous[wall],scene));
				v.previous[wall]=scene;
			}
		}
	}
}
