package com.omnispell.client.costume;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.omnispell.Omnispell;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The costumes' 3D pieces, made by bmc/tools/costumes from the character designs: for each part of the body, the visible
 * faces of its pieces as rectangles of one colour, in that part's own space (y down, -z the front; units of {@code scale}
 * skin pixels). Read from the mod's own files once, when first worn.
 */
public final class CostumeModels {
	private CostumeModels() {
	}

	/** One part's faces: a direction each (0..5 = -z, +z, -x, +x, -y, +y), six numbers each (min x, y, z, max x, y, z, in
	 * blocks; one span is flat) and a colour each. */
	public record Bone(byte[] dirs, float[] boxes, int[] colors) {
		public int size() {
			return colors.length;
		}
	}

	public record Model(Map<String, Bone> bones) {
		public Bone bone(String name) {
			return bones.get(name);
		}
	}

	private static final Map<String, Model> MODELS = new HashMap<>();

	public static synchronized Model get(String name) {
		return MODELS.computeIfAbsent(name, CostumeModels::load);
	}

	private static Model load(String name) {
		Map<String, Bone> bones = new HashMap<>();
		try (InputStream in = CostumeModels.class.getResourceAsStream("/assets/omnispell/costumes/" + name + ".json")) {
			if (in == null) throw new IllegalStateException("missing");
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			float unit = root.has("scale") ? root.get("scale").getAsFloat() / 16f : 1f / 16f;
			for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("faces").entrySet()) {
				JsonArray list = e.getValue().getAsJsonArray();
				byte[] dirs = new byte[list.size()];
				float[] boxes = new float[list.size() * 6];
				int[] colors = new int[list.size()];
				for (int i = 0; i < list.size(); i++) {
					JsonArray f = list.get(i).getAsJsonArray();
					dirs[i] = f.get(0).getAsByte();
					for (int k = 0; k < 6; k++) boxes[i * 6 + k] = f.get(1 + k).getAsFloat() * unit;
					colors[i] = 0xFF000000 | f.get(7).getAsInt();
				}
				bones.put(e.getKey(), new Bone(dirs, boxes, colors));
			}
		} catch (Exception e) {
			Omnispell.LOG.error("Could not load the costume {}", name, e);
		}
		return new Model(bones);
	}
}
