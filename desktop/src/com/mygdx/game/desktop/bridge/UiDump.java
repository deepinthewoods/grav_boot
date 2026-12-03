package com.mygdx.game.desktop.bridge;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.SelectBox;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.ui.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Serializes the scene2d actor tree and finds actors by selector. GL thread only. */
final class UiDump {
	private UiDump() {}

	/** An actor located by {@link #find}, with its screen-space rectangle (libGDX screen coords, y down). */
	static final class Match {
		Actor actor;
		String id;
		float sx, sy, sw, sh;

		float centerX() { return sx + sw / 2f; }
		float centerY() { return sy + sh / 2f; }
	}

	static Map<String, Object> dump(Stage stage, boolean all) {
		List<Object> actors = new ArrayList<Object>();
		Group root = stage.getRoot();
		for (int i = 0; i < root.getChildren().size; i++) {
			Object n = node(stage, root.getChildren().get(i), String.valueOf(i), all);
			if (n != null) actors.add(n);
		}
		return BridgeJson.obj("stage", BridgeJson.obj("width", stage.getWidth(), "height", stage.getHeight()), "actors", actors);
	}

	static int countActors(Group g) {
		int n = 0;
		for (int i = 0; i < g.getChildren().size; i++) {
			Actor a = g.getChildren().get(i);
			n++;
			if (a instanceof Group) n += countActors((Group) a);
		}
		return n;
	}

	static String className(Actor a) {
		Class<?> c = a.getClass();
		String n = c.getSimpleName();
		boolean anon = false;
		while (n.isEmpty() && c.getSuperclass() != null) {
			anon = true;
			c = c.getSuperclass();
			n = c.getSimpleName();
		}
		return anon ? n + "(anon)" : n;
	}

	static String textOf(Actor a) {
		if (a instanceof Label) return ((Label) a).getText().toString();
		if (a instanceof TextButton) return ((TextButton) a).getText().toString();
		if (a instanceof TextField) return ((TextField) a).getText();
		if (a instanceof Window) return ((Window) a).getTitleLabel().getText().toString();
		if (a instanceof SelectBox) {
			Object sel = ((SelectBox<?>) a).getSelected();
			return sel == null ? null : sel.toString();
		}
		return null;
	}

	private static float[] screenRect(Stage stage, Actor a) {
		Vector2 p0 = a.localToStageCoordinates(new Vector2(0, 0));
		Vector2 p1 = a.localToStageCoordinates(new Vector2(a.getWidth(), a.getHeight()));
		Vector2 s0 = stage.stageToScreenCoordinates(new Vector2(p0));
		Vector2 s1 = stage.stageToScreenCoordinates(new Vector2(p1));
		return new float[] {
			Math.min(p0.x, p1.x), Math.min(p0.y, p1.y), Math.abs(p1.x - p0.x), Math.abs(p1.y - p0.y),
			Math.min(s0.x, s1.x), Math.min(s0.y, s1.y), Math.abs(s1.x - s0.x), Math.abs(s1.y - s0.y)};
	}

	private static Map<String, Object> rect(float x, float y, float w, float h) {
		return BridgeJson.obj("x", Math.round(x * 10f) / 10f, "y", Math.round(y * 10f) / 10f, "w", Math.round(w * 10f) / 10f, "h", Math.round(h * 10f) / 10f);
	}

	private static Map<String, Object> node(Stage stage, Actor a, String id, boolean all) {
		if (!all && !a.isVisible()) return null;
		float[] r = screenRect(stage, a);
		Map<String, Object> m = BridgeJson.obj(
			"id", id,
			"class", className(a),
			"name", a.getName(),
			"text", textOf(a),
			"visible", a.isVisible(),
			"touchable", a.getTouchable().name(),
			"listeners", a.getListeners().size,
			"stage", rect(r[0], r[1], r[2], r[3]),
			"screen", rect(r[4], r[5], r[6], r[7]));
		if (a instanceof Group) {
			Group g = (Group) a;
			List<Object> kids = new ArrayList<Object>();
			for (int i = 0; i < g.getChildren().size; i++) {
				Object n = node(stage, g.getChildren().get(i), id + "/" + i, all);
				if (n != null) kids.add(n);
			}
			m.put("children", kids);
		}
		return m;
	}

	/**
	 * Finds visible actors matching a selector: "path=0/3/1", "name=foo", "text=Play", or a bare value matching
	 * the path id, the actor name, or the exact text.
	 */
	static List<Match> find(Stage stage, String selector, boolean all) {
		String mode = null, value = selector;
		for (String p : new String[] {"path=", "name=", "text="}) {
			if (selector.startsWith(p)) {
				mode = p.substring(0, p.length() - 1);
				value = selector.substring(p.length());
			}
		}
		List<Match> out = new ArrayList<Match>();
		collect(stage, stage.getRoot(), "", mode, value, all, out);
		return out;
	}

	private static void collect(Stage stage, Group g, String prefix, String mode, String value, boolean all, List<Match> out) {
		for (int i = 0; i < g.getChildren().size; i++) {
			Actor a = g.getChildren().get(i);
			if (!all && !a.isVisible()) continue;
			String id = prefix.isEmpty() ? String.valueOf(i) : prefix + "/" + i;
			boolean hit;
			if ("path".equals(mode)) hit = id.equals(value);
			else if ("name".equals(mode)) hit = value.equals(a.getName());
			else if ("text".equals(mode)) hit = value.equals(textOf(a));
			else hit = id.equals(value) || value.equals(a.getName()) || value.equals(textOf(a));
			if (hit) {
				float[] r = screenRect(stage, a);
				Match m = new Match();
				m.actor = a;
				m.id = id;
				m.sx = r[4];
				m.sy = r[5];
				m.sw = r[6];
				m.sh = r[7];
				out.add(m);
			}
			if (a instanceof Group) collect(stage, (Group) a, id, mode, value, all, out);
		}
	}
}
