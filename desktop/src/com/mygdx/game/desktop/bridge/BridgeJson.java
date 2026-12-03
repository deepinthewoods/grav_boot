package com.mygdx.game.desktop.bridge;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Tiny JSON serializer for Map / List / String / Number / Boolean / null (no external deps). */
final class BridgeJson {
	private BridgeJson() {}

	/** Builds an ordered map from alternating key, value arguments. */
	static Map<String, Object> obj(Object... kv) {
		LinkedHashMap<String, Object> m = new LinkedHashMap<String, Object>();
		for (int i = 0; i + 1 < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
		return m;
	}

	static String stringify(Object o) {
		StringBuilder sb = new StringBuilder();
		write(sb, o);
		return sb.toString();
	}

	@SuppressWarnings("unchecked")
	private static void write(StringBuilder sb, Object o) {
		if (o == null) {
			sb.append("null");
		} else if (o instanceof String || o instanceof Character || o instanceof Enum) {
			quote(sb, o.toString());
		} else if (o instanceof Float || o instanceof Double) {
			double d = ((Number) o).doubleValue();
			if (Double.isNaN(d) || Double.isInfinite(d)) sb.append("null");
			else sb.append(o.toString());
		} else if (o instanceof Number || o instanceof Boolean) {
			sb.append(o.toString());
		} else if (o instanceof Map) {
			sb.append('{');
			boolean first = true;
			for (Map.Entry<String, Object> e : ((Map<String, Object>) o).entrySet()) {
				if (!first) sb.append(',');
				first = false;
				quote(sb, e.getKey());
				sb.append(':');
				write(sb, e.getValue());
			}
			sb.append('}');
		} else if (o instanceof List) {
			sb.append('[');
			boolean first = true;
			for (Object v : (List<Object>) o) {
				if (!first) sb.append(',');
				first = false;
				write(sb, v);
			}
			sb.append(']');
		} else {
			quote(sb, o.toString());
		}
	}

	private static void quote(StringBuilder sb, String s) {
		sb.append('"');
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			switch (c) {
			case '"': sb.append("\\\""); break;
			case '\\': sb.append("\\\\"); break;
			case '\n': sb.append("\\n"); break;
			case '\r': sb.append("\\r"); break;
			case '\t': sb.append("\\t"); break;
			default:
				if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
				else sb.append(c);
			}
		}
		sb.append('"');
	}
}
