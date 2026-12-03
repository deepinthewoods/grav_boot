package com.mygdx.game.desktop.bridge;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Wraps the real libGDX Input. Polling methods return real OR virtual state; inject* methods update virtual state and
 * also deliver the event to the registered InputProcessor. All methods except the HTTP-independent helpers must be
 * called on the GL thread. Coordinates are libGDX screen coordinates (origin top-left, y down).
 */
public class BridgeInput implements Input {
	private static final int MAX_POINTERS = 20;
	private static final int MAX_BUTTONS = 8;

	private final Input real;
	private final boolean golden = Boolean.getBoolean("golden");
	private InputProcessor goldenProcessor;

	private final boolean[] keyHeld = new boolean[256];
	private final boolean[] keyJust = new boolean[256];

	private final boolean[] ptrDown = new boolean[MAX_POINTERS];
	private final int[] ptrX = new int[MAX_POINTERS];
	private final int[] ptrY = new int[MAX_POINTERS];
	private final int[] ptrDX = new int[MAX_POINTERS];
	private final int[] ptrDY = new int[MAX_POINTERS];
	private final int[] ptrButton = new int[MAX_POINTERS];
	private final boolean[] buttonHeld = new boolean[MAX_BUTTONS];
	private boolean justTouched;

	/** True while the virtual pointer position (pointer 0) takes precedence over the real mouse position. */
	private boolean virtualPointer;
	private int lastRealX = Integer.MIN_VALUE, lastRealY = Integer.MIN_VALUE;

	public BridgeInput(Input real) {
		this.real = real;
		virtualPointer = golden;
	}

	// ------------------------------------------------------------------ frame hooks

	/** Called once per advancing frame before game code runs. */
	void beginFrame() {
		if (golden) return;
		int rx = real.getX(), ry = real.getY();
		if (lastRealX != Integer.MIN_VALUE && (rx != lastRealX || ry != lastRealY)) virtualPointer = false; // real mouse moved: it wins
		lastRealX = rx;
		lastRealY = ry;
	}

	/** Called once per advancing frame after game code ran: just-pressed flags last exactly one frame. */
	void endFrame() {
		java.util.Arrays.fill(keyJust, false);
		java.util.Arrays.fill(ptrDX, 0);
		java.util.Arrays.fill(ptrDY, 0);
		justTouched = false;
	}

	/** Releases every virtual key / pointer (delivering key-up / touch-up events). */
	void releaseAll() {
		for (int k = 0; k < keyHeld.length; k++) if (keyHeld[k]) injectKeyUp(k);
		for (int p = 0; p < MAX_POINTERS; p++) if (ptrDown[p]) injectTouchUp(ptrX[p], ptrY[p], p, ptrButton[p]);
	}

	boolean isKeyHeldVirtual(int key) {
		return key >= 0 && key < 256 && keyHeld[key];
	}

	int virtualX() { return ptrX[0]; }
	int virtualY() { return ptrY[0]; }
	boolean isVirtualPointerActive() { return virtualPointer; }

	String describeState() {
		StringBuilder keys = new StringBuilder();
		for (int k = 0; k < 256; k++) if (keyHeld[k]) keys.append(Keys.toString(k)).append(' ');
		int touches = 0;
		for (boolean b : ptrDown) if (b) touches++;
		return "keys=[" + keys.toString().trim() + "] touches=" + touches;
	}

	// ------------------------------------------------------------------ injection

	private InputProcessor processor() {
		return golden ? goldenProcessor : real.getInputProcessor();
	}

	private static int ptr(int pointer) {
		if (pointer < 0 || pointer >= MAX_POINTERS) throw new IllegalArgumentException("pointer out of range: " + pointer);
		return pointer;
	}

	public void injectKeyDown(int key) {
		if (key < 0 || key > 255) throw new IllegalArgumentException("keycode out of range: " + key);
		if (keyHeld[key]) return;
		keyHeld[key] = true;
		keyJust[key] = true;
		InputProcessor p = processor();
		if (p != null) p.keyDown(key);
	}

	public void injectKeyUp(int key) {
		if (key < 0 || key > 255) throw new IllegalArgumentException("keycode out of range: " + key);
		if (!keyHeld[key]) return;
		keyHeld[key] = false;
		InputProcessor p = processor();
		if (p != null) p.keyUp(key);
	}

	public void injectKeyTyped(char c) {
		InputProcessor p = processor();
		if (p != null) p.keyTyped(c);
	}

	public void injectTouchDown(int x, int y, int pointer, int button) {
		ptr(pointer);
		if (button < 0 || button >= MAX_BUTTONS) throw new IllegalArgumentException("button out of range: " + button);
		setPos(x, y, pointer);
		ptrDown[pointer] = true;
		ptrButton[pointer] = button;
		buttonHeld[button] = true;
		justTouched = true;
		InputProcessor p = processor();
		if (p != null) p.touchDown(x, y, pointer, button);
	}

	public void injectTouchUp(int x, int y, int pointer, int button) {
		ptr(pointer);
		setPos(x, y, pointer);
		ptrDown[pointer] = false;
		if (button >= 0 && button < MAX_BUTTONS) buttonHeld[button] = false;
		InputProcessor p = processor();
		if (p != null) p.touchUp(x, y, pointer, button);
	}

	public void injectTouchDragged(int x, int y, int pointer) {
		ptr(pointer);
		setPos(x, y, pointer);
		InputProcessor p = processor();
		if (p != null) p.touchDragged(x, y, pointer);
	}

	public void injectMouseMoved(int x, int y) {
		setPos(x, y, 0);
		InputProcessor p = processor();
		if (p != null) p.mouseMoved(x, y);
	}

	public void injectScrolled(int amount) {
		InputProcessor p = processor();
		if (p != null) p.scrolled(amount);
	}

	/** True when pointer has a virtual touch active. */
	public boolean isVirtualTouched(int pointer) {
		return pointer >= 0 && pointer < MAX_POINTERS && ptrDown[pointer];
	}

	private void setPos(int x, int y, int pointer) {
		ptrDX[pointer] += x - ptrX[pointer];
		ptrDY[pointer] += y - ptrY[pointer];
		ptrX[pointer] = x;
		ptrY[pointer] = y;
		if (pointer == 0) virtualPointer = true;
	}

	// ------------------------------------------------------------------ polling (real OR virtual)

	@Override
	public int getX() {
		return virtualPointer ? ptrX[0] : real.getX();
	}

	@Override
	public int getX(int pointer) {
		if (pointer == 0) return getX();
		if (pointer > 0 && pointer < MAX_POINTERS && ptrDown[pointer]) return ptrX[pointer];
		return golden ? 0 : real.getX(pointer);
	}

	@Override
	public int getY() {
		return virtualPointer ? ptrY[0] : real.getY();
	}

	@Override
	public int getY(int pointer) {
		if (pointer == 0) return getY();
		if (pointer > 0 && pointer < MAX_POINTERS && ptrDown[pointer]) return ptrY[pointer];
		return golden ? 0 : real.getY(pointer);
	}

	@Override
	public int getDeltaX() {
		return (golden ? 0 : real.getDeltaX()) + ptrDX[0];
	}

	@Override
	public int getDeltaX(int pointer) {
		return (golden ? 0 : real.getDeltaX(pointer)) + (pointer >= 0 && pointer < MAX_POINTERS ? ptrDX[pointer] : 0);
	}

	@Override
	public int getDeltaY() {
		return (golden ? 0 : real.getDeltaY()) + ptrDY[0];
	}

	@Override
	public int getDeltaY(int pointer) {
		return (golden ? 0 : real.getDeltaY(pointer)) + (pointer >= 0 && pointer < MAX_POINTERS ? ptrDY[pointer] : 0);
	}

	@Override
	public boolean isTouched() {
		if (!golden && real.isTouched()) return true;
		for (boolean b : ptrDown) if (b) return true;
		return false;
	}

	@Override
	public boolean justTouched() {
		return (!golden && real.justTouched()) || justTouched;
	}

	@Override
	public boolean isTouched(int pointer) {
		return (!golden && real.isTouched(pointer)) || (pointer >= 0 && pointer < MAX_POINTERS && ptrDown[pointer]);
	}

	@Override
	public float getPressure() {
		return getPressure(0);
	}

	@Override
	public float getPressure(int pointer) {
		float r = golden ? 0 : real.getPressure(pointer);
		return r > 0 ? r : (pointer >= 0 && pointer < MAX_POINTERS && ptrDown[pointer] ? 1f : 0f);
	}

	@Override
	public boolean isButtonPressed(int button) {
		return (!golden && real.isButtonPressed(button)) || (button >= 0 && button < MAX_BUTTONS && buttonHeld[button]);
	}

	@Override
	public boolean isKeyPressed(int key) {
		if (key == Keys.ANY_KEY) {
			if (!golden && real.isKeyPressed(key)) return true;
			for (boolean b : keyHeld) if (b) return true;
			return false;
		}
		return (!golden && real.isKeyPressed(key)) || (key > 0 && key < 256 && keyHeld[key]);
	}

	@Override
	public boolean isKeyJustPressed(int key) {
		if (key == Keys.ANY_KEY) {
			if (!golden && real.isKeyJustPressed(key)) return true;
			for (boolean b : keyJust) if (b) return true;
			return false;
		}
		return (!golden && real.isKeyJustPressed(key)) || (key > 0 && key < 256 && keyJust[key]);
	}

	// ------------------------------------------------------------------ pure delegation

	@Override public float getAccelerometerX() { return real.getAccelerometerX(); }
	@Override public float getAccelerometerY() { return real.getAccelerometerY(); }
	@Override public float getAccelerometerZ() { return real.getAccelerometerZ(); }
	@Override public float getGyroscopeX() { return real.getGyroscopeX(); }
	@Override public float getGyroscopeY() { return real.getGyroscopeY(); }
	@Override public float getGyroscopeZ() { return real.getGyroscopeZ(); }
	@Override public void getTextInput(TextInputListener listener, String title, String text, String hint) { real.getTextInput(listener, title, text, hint); }
	@Override public void setOnscreenKeyboardVisible(boolean visible) { real.setOnscreenKeyboardVisible(visible); }
	@Override public void vibrate(int milliseconds) { real.vibrate(milliseconds); }
	@Override public void vibrate(long[] pattern, int repeat) { real.vibrate(pattern, repeat); }
	@Override public void cancelVibrate() { real.cancelVibrate(); }
	@Override public float getAzimuth() { return real.getAzimuth(); }
	@Override public float getPitch() { return real.getPitch(); }
	@Override public float getRoll() { return real.getRoll(); }
	@Override public void getRotationMatrix(float[] matrix) { real.getRotationMatrix(matrix); }
	@Override public long getCurrentEventTime() { return real.getCurrentEventTime(); }
	@Override public void setCatchBackKey(boolean catchBack) { real.setCatchBackKey(catchBack); }
	@Override public boolean isCatchBackKey() { return real.isCatchBackKey(); }
	@Override public void setCatchMenuKey(boolean catchMenu) { real.setCatchMenuKey(catchMenu); }
	@Override public boolean isCatchMenuKey() { return real.isCatchMenuKey(); }
	@Override public void setInputProcessor(InputProcessor processor) {
		if (golden) goldenProcessor = processor;
		else real.setInputProcessor(processor);
	}
	@Override public InputProcessor getInputProcessor() { return golden ? goldenProcessor : real.getInputProcessor(); }
	@Override public boolean isPeripheralAvailable(Peripheral peripheral) { return real.isPeripheralAvailable(peripheral); }
	@Override public int getRotation() { return real.getRotation(); }
	@Override public Orientation getNativeOrientation() { return real.getNativeOrientation(); }
	@Override public void setCursorCatched(boolean catched) { real.setCursorCatched(catched); }
	@Override public boolean isCursorCatched() { return real.isCursorCatched(); }
	@Override public void setCursorPosition(int x, int y) { real.setCursorPosition(x, y); }

	// ------------------------------------------------------------------ key names

	private static Map<String, Integer> keyNames;

	/** Case-insensitive key lookup: Input.Keys constant names (SPACE, ESCAPE, NUM_1), Keys.toString names ("Space", "L-Shift") and a few aliases. */
	static int keyCode(String name) {
		if (keyNames == null) {
			Map<String, Integer> m = new LinkedHashMap<String, Integer>();
			for (int i = 0; i < 256; i++) {
				String s = Keys.toString(i);
				if (s != null) addName(m, s, i);
			}
			for (Field f : Keys.class.getFields()) {
				if (Modifier.isStatic(f.getModifiers()) && f.getType() == int.class) {
					try {
						int v = f.getInt(null);
						if (v >= 0 && v < 256) addName(m, f.getName(), v);
					} catch (IllegalAccessException ignored) {
					}
				}
			}
			addName(m, "ESC", Keys.ESCAPE);
			addName(m, "RETURN", Keys.ENTER);
			addName(m, "CTRL", Keys.CONTROL_LEFT);
			addName(m, "CONTROL", Keys.CONTROL_LEFT);
			addName(m, "SHIFT", Keys.SHIFT_LEFT);
			addName(m, "ALT", Keys.ALT_LEFT);
			addName(m, "SPACEBAR", Keys.SPACE);
			addName(m, "DELETE", Keys.FORWARD_DEL);
			keyNames = m;
		}
		Integer v = keyNames.get(norm(name));
		if (v == null) throw new IllegalArgumentException("unknown key '" + name + "' (use Input.Keys names like SPACE, A, LEFT, ESCAPE, F1, NUM_1, or code=<int>)");
		return v;
	}

	private static String norm(String s) {
		return s.trim().toUpperCase().replace(' ', '_').replace('-', '_');
	}

	private static void addName(Map<String, Integer> m, String name, int code) {
		String n = norm(name);
		// later registrations win: reflected constants override toString names, aliases override both
		m.put(n, code);
	}
}
