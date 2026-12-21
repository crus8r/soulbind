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
 * The costumes' 3D pieces, made by bmc/tools/costumes from the character designs: for each part of the body, boxes of one
 * colour in that part's own space (skin pixels, y down, -z the front). Read from the mod's own files once, when first worn.
 */
public final class CostumeModels {
	private CostumeModels() {
	}

	/** One part's boxes: six numbers each (min x, y, z, max x, y, z) and a colour each. */
	public record Bone(float[] boxes, int[] colors) {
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
			for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("bones").entrySet()) {
				JsonArray list = e.getValue().getAsJsonArray();
				float[] boxes = new float[list.size() * 6];
				int[] colors = new int[list.size()];
				for (int i = 0; i < list.size(); i++) {
					JsonArray b = list.get(i).getAsJsonArray();
					for (int k = 0; k < 6; k++) boxes[i * 6 + k] = b.get(k).getAsFloat();
					colors[i] = 0xFF000000 | b.get(6).getAsInt();
				}
				bones.put(e.getKey(), new Bone(boxes, colors));
			}
		} catch (Exception e) {
			Omnispell.LOG.error("Could not load the costume {}", name, e);
		}
		return new Model(bones);
	}
}
