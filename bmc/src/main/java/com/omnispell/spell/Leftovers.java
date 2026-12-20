package com.omnispell.spell;

import com.omnispell.Omnispell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a spell changed for a while, written down as it goes (a ritual's keep, a conjured wall, trees turned to stone),
 * so that if the game crashes or is killed before it fades, the next start puts it back instead of leaving it in the
 * world for good. A normal shutdown puts everything back itself and leaves nothing to do.
 */
public final class Leftovers {
	private Leftovers() {
	}

	private record Entry(ResourceKey<Level> dimension, BlockPos pos, BlockState before, BlockState now) {
	}

	private static final Map<Long, Entry> HELD = new LinkedHashMap<>();
	private static long next = 1;
	private static boolean dirty;
	private static Path file;

	private static Path file(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve("omnispell").resolve("leftovers.dat");
	}

	/** Notes a block a spell changed for a while; returns the note's number, to let it go when the block is put back. */
	public static long hold(ServerLevel level, BlockPos pos, BlockState before, BlockState now) {
		long id = next++;
		HELD.put(id, new Entry(level.dimension(), pos.immutable(), before, now));
		dirty = true;
		return id;
	}

	/** The block changed again while held (solid to glass as it fades). */
	public static void now(long id, BlockState now) {
		Entry e = HELD.get(id);
		if (e == null) return;
		HELD.put(id, new Entry(e.dimension(), e.pos(), e.before(), now));
		dirty = true;
	}

	/** The block was put back (or left for good on purpose): nothing to do for it after a crash. */
	public static void release(long id) {
		if (HELD.remove(id) != null) dirty = true;
	}

	/** On starting: whatever a crash left standing goes back as it was. */
	public static void started(MinecraftServer server) {
		HELD.clear();
		dirty = false;
		file = file(server);
		if (!Files.exists(file)) return;
		int restored = 0;
		try {
			CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
			var blocks = server.registryAccess().lookupOrThrow(Registries.BLOCK);
			ListTag list = root.omni$getListOrEmpty("held");
			// the latest first, so a block changed twice ends as it was before either
			for (int i = list.size() - 1; i >= 0; i--) {
				CompoundTag t = list.omni$getCompoundOrEmpty(i);
				ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.omni$getStringOr("dim", "minecraft:overworld"))));
				if (level == null) continue;
				BlockPos pos = BlockPos.of(t.omni$getLongOr("pos", 0L));
				BlockState before = NbtUtils.readBlockState(blocks, t.omni$getCompoundOrEmpty("before"));
				BlockState now = NbtUtils.readBlockState(blocks, t.omni$getCompoundOrEmpty("now"));
				BlockState here = level.getBlockState(pos);
				if (here.is(now.getBlock()) || here.isAir()) {
					level.setBlock(pos, before, 2);
					restored++;
				}
			}
			Files.deleteIfExists(file);
		} catch (Exception e) {
			Omnispell.LOG.error("Could not put back what spells left after a crash", e);
		}
		if (restored > 0) Omnispell.LOG.info("Put back {} blocks that spells had changed for a while when the game last stopped without closing", restored);
	}

	/** Every few seconds, if anything changed, the notes go to disk. */
	public static void tick(MinecraftServer server) {
		if (dirty && server.getTickCount() % 60 == 0) write();
	}

	/** On a normal shutdown, after everything has been put back. */
	public static void stopped() {
		HELD.clear();
		dirty = true;
		write();
		file = null;
	}

	private static void write() {
		if (file == null) return;
		dirty = false;
		try {
			if (HELD.isEmpty()) {
				Files.deleteIfExists(file);
				return;
			}
			ListTag list = new ListTag();
			for (Entry e : HELD.values()) {
				CompoundTag t = new CompoundTag();
				t.putString("dim", e.dimension().location().toString());
				t.putLong("pos", e.pos().asLong());
				t.put("before", NbtUtils.writeBlockState(e.before()));
				t.put("now", NbtUtils.writeBlockState(e.now()));
				list.add(t);
			}
			CompoundTag root = new CompoundTag();
			root.put("held", list);
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling("leftovers.tmp");
			NbtIo.writeCompressed(root, tmp);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception e) {
			Omnispell.LOG.error("Could not write down what spells changed for a while", e);
		}
	}

	/** For tests: how many blocks are held. */
	public static int held() {
		return HELD.size();
	}

	/** For tests: as if the game had crashed now and started again. */
	public static void crashForTest(MinecraftServer server) {
		write();
		HELD.clear();
		started(server);
	}

	/** For tests: write now. */
	public static void flushForTest() {
		write();
	}
}
