# Code Review: Grav Boot / DungeonPunch

## Project Overview

This is a 2D platformer/action game built with LibGDX featuring:
- Entity-Component-System (ECS) architecture using a modified Ashley framework
- Custom action queue system for behavior management
- Procedurally generated levels with A* pathfinding
- Multi-layer animation system
- Cross-platform support (Desktop, Android, iOS, Web)

---

## Executive Summary

The codebase shows solid foundations with good use of ECS patterns and object pooling. However, there are several areas where architectural improvements could significantly enhance maintainability, performance, and code clarity.

**Key Concerns:**
1. God object anti-pattern in `GameInstance`
2. Excessive static/global state throughout the codebase
3. Code duplication in `ActionList.update()` and `updateRender()`
4. Magic numbers and hardcoded values
5. Initialization complexity with sequential switch-case loading
6. Incomplete error handling and resource cleanup

---

## Detailed Analysis

### 1. GameInstance: The God Object Problem

**Location:** `core/src/com/niz/GameInstance.java`

**Issue:** `GameInstance` is a 726-line class that handles:
- Screen lifecycle
- System initialization (40+ systems)
- Input processing
- UI management
- Camera setup
- Asset loading
- Game loop rendering
- Event observation

**Impact:**
- Difficult to test in isolation
- Hard to understand entry points
- Changes to one concern risk breaking others
- High cognitive load for developers

**Recommendations:**

```
Suggested Refactoring:
GameInstance
  +-- SystemInitializer       // Handles all engine.addSystem() calls
  +-- AssetLoader             // Manages texture atlases, fonts, skins
  +-- InputManager            // Configures InputMultiplexer, key handlers
  +-- ScreenManager           // Manages UI screens (inventory, character, menu)
  +-- GameRenderer            // Handles render() logic
  +-- GameLoopController      // Manages fixed timestep, pause logic
```

The `create()` method's progressive loading via switch-case (cases 1-30) is creative but hard to follow. Consider a state machine or explicit loading phases.

---

### 2. Static/Global State Proliferation

**Locations:** Multiple files

**Examples:**
```java
// Main.java
public static Prefs prefs;
public static float ar;
public static float timeStep = 1f/256f;

// Data.java
public static Json json;
public static KryoPool kryoPool;
public static Color[] colors;
public static IntMap<String> strings;

// GameInstance.java
public static boolean unPause;
public static float accum;
public static boolean paused;
public static boolean pixelScrolling;

// SpriteAnimation.java
public static AnimSet anims;
static IntArray tmpLayerIDs, tmpGuideIDs;

// Inventory.java
public static IntMap<ItemDef> defs;
public static Item defaultItem;
public static int nextHash;
```

**Impact:**
- Makes unit testing extremely difficult
- Creates hidden dependencies between classes
- Race conditions in multithreaded scenarios
- Hard to reason about state changes

**Recommendations:**

1. **Inject dependencies** rather than accessing static fields:
```java
// Instead of:
Main.prefs.getSetting();

// Use:
public class SomeSystem {
    private final Prefs prefs;
    public SomeSystem(Prefs prefs) { this.prefs = prefs; }
}
```

2. **Use a ServiceLocator or Context object** for truly global state:
```java
public class GameContext {
    private Prefs prefs;
    private KryoPool kryoPool;
    private Animations animations;
    // Getters...
}
```

3. **Move static temp variables to instance level** or use pools:
```java
// Instead of:
static IntArray tmpLayerIDs = new IntArray();

// Use:
private final IntArray tmpLayerIDs = new IntArray();
// Or obtain from pool and release after use
```

---

### 3. Code Duplication in ActionList

**Location:** `core/src/com/niz/action/ActionList.java`

**Issue:** `update()` (lines 31-67) and `updateRender()` (lines 250-287) are nearly identical.

```java
public void update(float dt) {
    currentTime += dt;
    lanes = Action.LANE_DELAY;
    if (actions.isEmpty()) return;
    Action action = actions.getFirst();
    while (action.getNext() != null) {
        // ... 30 lines of iteration logic
        action.update(dt);
        // ...
    }
}

public void updateRender(float dt) {
    currentTime += dt;
    lanes = Action.LANE_DELAY;
    if (actions.isEmpty()) return;
    Action action = actions.getFirst();
    while (action.getNext() != null) {
        // ... identical 30 lines of iteration logic
        action.updateRender(dt);
        // ...
    }
}
```

**Recommendation:** Extract common logic:

```java
private void processActions(float dt, ActionProcessor processor) {
    currentTime += dt;
    lanes = Action.LANE_DELAY;
    if (actions.isEmpty()) return;

    Action action = actions.getFirst();
    while (action.getNext() != null) {
        Action next = action.getNext();
        if ((lanes & action.lanes) != 0) {
            action = next;
            continue;
        }
        if (action.first) {
            action.first = false;
            action.onStart();
        }

        processor.process(action, dt);

        if (action.isBlocking) lanes |= action.lanes;
        if (action.isFinished) {
            action.onEnd();
            actions.remove(action);
            // ... cleanup
        }
        action = next;
    }
}

public void update(float dt) {
    processActions(dt, (action, delta) -> action.update(delta));
}

public void updateRender(float dt) {
    processActions(dt, (action, delta) -> action.updateRender(delta));
}
```

---

### 4. Magic Numbers and Hardcoded Values

**Locations:** Throughout codebase

**Examples:**
```java
// GameInstance.java
batch = new SpriteBatchN(50);
mapBatch = new SpriteBatchN(1000);
rightBatch = new SpriteBatchN(5460);  // Why 5460?

// Main.java
public static float timeStep = 1f/256f;
tcp = 1000, udp = 1000;

// PlatformerFactory.java
public static final int CHAR_SELECT_SPACING = 4;
public static final int CHAR_SELECT_CHARACTERS = 6;
public static final int PATHFINDING_COUNT = 32;

// SpriteAnimation.java
new AnimationContainer[Animations.TOTAL_ANIMS];  // Good!
new int[16];  // Why 16? Use constant
new Guide[16];
new boolean[16];

// Data.java color indices
BLACK_INDEX = 21, VERY_DARK_GREY_INDEX = 1, ...
```

**Recommendations:**

1. **Create a Configuration class:**
```java
public class GameConfig {
    public static final int SPRITE_BATCH_SIZE = 50;
    public static final int MAP_BATCH_SIZE = 1000;
    public static final int ENTITY_BATCH_SIZE = 5460;

    public static final float FIXED_TIMESTEP = 1f / 256f;
    public static final int DEFAULT_TCP_PORT = 1000;
    public static final int DEFAULT_UDP_PORT = 1000;

    public static final int MAX_ANIMATION_LAYERS = 16;
    public static final int MAX_GUIDE_LAYERS = 16;
}
```

2. **Document non-obvious constants:**
```java
// 5460 = max sprites per batch before GPU flush threshold
private static final int ENTITY_BATCH_SIZE = 5460;
```

---

### 5. Initialization Complexity

**Location:** `GameInstance.create()` - The 30-stage switch case

**Issue:** System initialization spans 300+ lines in a single method with a switch statement:

```java
switch (progress++) {
    case 1:
        uiAtlas = new TextureAtlas(...);
        break;
    case 2:
        playerAtlas = new TextureAtlas(...);
        break;
    // ... through case 30
}
```

**Problems:**
- Hard to understand dependencies between stages
- Difficult to add new systems without risk
- No clear separation of concerns
- The progress variable is implicitly shared

**Recommendations:**

1. **Use a Loading Phase Pattern:**
```java
public interface LoadingPhase {
    String getName();
    float getProgress();  // 0.0 to 1.0
    void execute(GameContext context);
    boolean isComplete();
}

public class AssetLoadingPhase implements LoadingPhase { ... }
public class SystemInitPhase implements LoadingPhase { ... }
public class UISetupPhase implements LoadingPhase { ... }

// Usage:
List<LoadingPhase> phases = Arrays.asList(
    new AssetLoadingPhase(),
    new SystemInitPhase(),
    new UISetupPhase()
);
```

2. **Group related systems:**
```java
private void initRenderingSystems(EngineNiz engine) {
    engine.addSystem(new MapRenderSystem(...));
    engine.addSystem(new SpriteAnimationSystem(...));
    engine.addSystem(new LightRenderSystem(...));
    // ...
}

private void initPhysicsSystems(EngineNiz engine) {
    engine.addSystem(new Physics2dSystem());
    engine.addSystem(new MapCollisionSystem());
    engine.addSystem(new BucketCollisionsSystem());
}
```

---

### 6. Resource Management Issues

**Location:** `GameInstance.dispose()`

**Current Code:**
```java
@Override
public void dispose() {
    engine.dispose();
    if (atlas != null) {
        atlas.dispose();
        uiAtlas.dispose();
        // playerAtlas.dispose(); // Commented out!
    }
}
```

**Issues:**
- `playerAtlas` not disposed (memory leak)
- `mapBatch`, `rightBatch`, `batch` not disposed
- `logo` texture not disposed
- `font`, `shapeR` not disposed
- `skin`, `stage` not disposed

**Recommendation:**

```java
@Override
public void dispose() {
    // Dispose in reverse order of creation
    if (stage != null) stage.dispose();
    if (skin != null) skin.dispose();
    if (shapeR != null) shapeR.dispose();
    if (font != null) font.dispose();
    if (logo != null) logo.dispose();

    if (rightBatch != null) rightBatch.dispose();
    if (mapBatch != null) mapBatch.dispose();
    if (batch != null) batch.dispose();

    if (atlas != null) atlas.dispose();
    if (uiAtlas != null) uiAtlas.dispose();
    if (playerAtlas != null) playerAtlas.dispose();

    if (engine != null) engine.dispose();
}
```

Consider using a `Disposable` collection pattern:
```java
private Array<Disposable> disposables = new Array<>();

// During init:
disposables.add(batch = new SpriteBatchN(50));

// In dispose:
for (Disposable d : disposables) d.dispose();
```

---

### 7. SpriteAnimation Complexity

**Location:** `core/src/com/niz/component/SpriteAnimation.java`

**Issue:** At 410 lines, this component has too many responsibilities:
- Animation state management
- Layer override logic
- Guide point calculations
- Time synchronization
- Angle-based flipping
- Limb index mapping

**Recommendations:**

1. **Extract AnimationStateManager:**
```java
public class AnimationStateManager {
    public void start(int animID) { ... }
    public void resume() { ... }
    public void syncAllTimesWithLayer(int layerIndex) { ... }
}
```

2. **Extract LayerOverrideSystem:**
```java
public class LayerOverrideSystem {
    public AnimationContainer overrideSpriteForLayer(...) { ... }
    public AnimationContainer overrideAnimationForLayer(...) { ... }
    public void disableAnimationOverride(int index) { ... }
}
```

3. **Move guide calculations to a dedicated class:**
```java
public class GuideCalculator {
    public void updateGuides(int smallest, boolean left) { ... }
}
```

---

### 8. Inventory Static Initialization

**Location:** `Inventory.initItemDefs()` (lines 183-312)

**Issue:** 130 lines of hardcoded item definitions in a static method:

```java
public static void initItemDefs() {
    ItemDef sword = new ItemDef("sword"){};
    sword.id = 16;
    sword.doings.add(new Doing("throw (back hand)", ...));
    // ... repeat for 20+ items
}
```

**Recommendations:**

1. **Move to external data files (JSON/YAML):**
```json
{
  "items": [
    {
      "id": 16,
      "name": "sword",
      "doings": [
        {"name": "throw (back hand)", "limb": 0, "type": "THROW"},
        {"name": "slash", "limb": 4, "type": "SLASH"}
      ]
    }
  ]
}
```

2. **Create an ItemDefLoader:**
```java
public class ItemDefLoader {
    public IntMap<ItemDef> loadFromJson(FileHandle file) { ... }
}
```

Benefits:
- Easier to modify items without recompiling
- Supports modding
- Cleaner code
- Can validate item data at load time

---

### 9. Commented-Out Code and Debug Artifacts

**Locations:** Throughout codebase

**Examples:**
```java
// GameInstance.java line 70-79:
//private OrthographicCamera gameCamera;
//private Texture playerDiffuseTex;
//private Texture playerNormalTex;
//private Texture mapDiffuseTex;
//private Texture mapNormalTex;

// Main.java lines 54-59:
//server = new ServerInstance(tcp, udp);
//client = new ClientInstance();
//server.updateThread.start();
//client.connect(ip, tcp, udp);

// PlatformerFactory.java lines 72-82:
/*charSelectRaces[2].raceID[Race.BACK_ARM] = Race.RED_DRAGON;
charSelectRaces[2].raceID[Race.FRONT_ARM] = Race.RED_DRAGON;
...*/
```

**Recommendation:** Remove commented code; use version control to recover old implementations if needed.

---

### 10. Inconsistent Pooling Patterns

**Locations:** Various

**Observed Patterns:**
```java
// Pattern 1: Direct Pools.obtain()
ActionList act = Pools.obtain(ActionList.class);

// Pattern 2: engine.createComponent()
Position pos = engine.createComponent(Position.class);

// Pattern 3: new keyword
e.add(new Control());
e.add(new Buckets());

// Pattern 4: Mixed in same method (PlatformerFactory.makePlayer)
Position pos = engine.createComponent(Position.class);  // Pooled
e.add(new Control());  // Not pooled
```

**Recommendation:** Standardize on `engine.createComponent()` for all components:

```java
// Consistent approach:
e.add(engine.createComponent(Control.class));
e.add(engine.createComponent(Buckets.class));
e.add(engine.createComponent(Body.class));
```

---

### 11. Race Condition Potential

**Location:** `ActionSystem` and multithreaded pathfinding

**Issue:** The `PathfindingUpdateSystem` appears to run on a separate thread, but shared state access isn't clearly synchronized:

```java
// ActionSystem maintains shared BinaryHeap:
public BinaryHeap<Action> actions = new BinaryHeap<Action>();

// ActionList.delayedActions references this same heap
```

**Recommendation:**
- Audit all cross-thread access
- Use `synchronized` blocks or concurrent collections where needed
- Consider using LibGDX's `Gdx.app.postRunnable()` for thread-safe updates

---

### 12. Missing Null Checks and Defensive Programming

**Location:** Various

**Examples:**
```java
// GameInstance.java line 208-209:
Entity player = engine.getSystem(PlayerSystem.class).getEntities().get(0);
// What if getEntities() is empty?

// ActionList.java line 169-175:
public boolean containsAction(Class<? extends Action> clas) {
    Action a = actions.getFirst();
    while (a.getNext() != null) {  // What if getFirst() returns null?
        ...
    }
}
```

**Recommendation:** Add null guards:
```java
public boolean containsAction(Class<? extends Action> clas) {
    if (actions.isEmpty()) return false;
    Action a = actions.getFirst();
    if (a == null) return false;
    // ...
}
```

---

### 13. Inefficient Collection Operations

**Location:** `ActionList.containsAction()`, `getAction()`, `remove()`, `size()`

**Issue:** These methods iterate through the entire linked list. With many actions, this becomes O(n) per call.

```java
public int size() {
    int c = 0;
    Action a = actions.getFirst();
    while (a.getNext() != null) {
        c++;
        a = a.getNext();
    }
    return c;
}
```

**Recommendations:**

1. **Maintain a size counter:**
```java
private int actionCount = 0;

public void addToStart(Action a) {
    actions.addFirst(a);
    actionCount++;
    a.parent = this;
}

public int size() { return actionCount; }
```

2. **Use a HashMap for action type lookups:**
```java
private IntMap<Action> actionsByType = new IntMap<>();

public boolean containsAction(Class<? extends Action> clas) {
    return actionsByType.containsKey(ClassReflection.getSimpleName(clas).hashCode());
}
```

---

### 14. Factory Method Inconsistencies

**Location:** `PlatformerFactory`

**Issue:** Entity creation methods have inconsistent component addition:

```java
public PooledEntity makePlayer(EngineNiz engine) {
    // Uses mix of:
    engine.createComponent(Position.class);  // Pooled component
    new Control();                            // Direct instantiation
    Pools.obtain(ActionList.class);           // Manual pool obtain
    new Body();                               // Direct instantiation
}
```

**Recommendation:** Create a consistent EntityBuilder pattern:

```java
public class EntityBuilder {
    private EngineNiz engine;
    private PooledEntity entity;

    public EntityBuilder(EngineNiz engine) {
        this.engine = engine;
        this.entity = engine.createEntity();
    }

    public <T extends Component> EntityBuilder with(Class<T> type) {
        entity.add(engine.createComponent(type));
        return this;
    }

    public <T extends Component> EntityBuilder with(Class<T> type, Consumer<T> config) {
        T component = engine.createComponent(type);
        config.accept(component);
        entity.add(component);
        return this;
    }

    public PooledEntity build() {
        return entity;
    }
}

// Usage:
PooledEntity player = new EntityBuilder(engine)
    .with(Position.class, pos -> pos.pos.set(250, 4))
    .with(Physics.class, phys -> phys.bodyTypeID = 1)
    .with(SpriteAnimation.class)
    .with(Control.class)
    .build();
```

---

## Performance Optimization Opportunities

### 1. Sprite Batching Analysis
The three separate `SpriteBatchN` instances (50, 1000, 5460 sprites) suggest potential for consolidation or better documentation of why separation is needed.

### 2. Pathfinding Graph Caching
Consider caching path results for common routes, especially in procedurally generated levels where terrain doesn't change.

### 3. Animation Frame Caching
The `SpriteAnimation.updateGuides()` method recalculates guide positions every frame. Consider dirty-flagging to skip unchanged calculations.

### 4. Component Mapper Optimization
Ensure all frequently-accessed ComponentMappers are static final:
```java
private static final ComponentMapper<Position> posM =
    ComponentMapper.getFor(Position.class);
```

---

## Testing Recommendations

The current architecture makes unit testing difficult due to:
- Heavy use of static state
- God objects
- Direct `new` instantiation instead of injection

**Priority testing targets:**
1. Action system logic (currently most complex)
2. Pathfinding algorithms
3. Collision detection
4. Inventory management
5. Animation state transitions

**Suggested testing infrastructure:**
- Create mock implementations of Engine, Entity
- Extract pure logic functions that can be tested in isolation
- Consider a test-friendly factory for component creation

---

## Summary of Priority Actions

| Priority | Issue | Effort | Impact |
|----------|-------|--------|--------|
| High | Fix resource leaks in dispose() | Low | High |
| High | Remove global static state | High | High |
| Medium | Refactor GameInstance | High | Medium |
| Medium | Extract ActionList duplication | Low | Medium |
| Medium | Define constants for magic numbers | Low | Medium |
| Low | Move item defs to data files | Medium | Low |
| Low | Standardize pooling patterns | Medium | Low |

---

## Conclusion

The codebase demonstrates solid game development fundamentals with effective use of ECS patterns, object pooling, and a creative action queue system. The main areas for improvement center around reducing coupling, eliminating global state, and improving code organization.

The suggested refactoring can be done incrementally without requiring a complete rewrite. Starting with the high-priority items (resource leaks, critical static state reduction) will provide immediate benefits while larger refactoring efforts can be planned over time.
