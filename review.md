# Code Review and Improvement Suggestions for Grav Boot

This document outlines suggested improvements for the `grav_boot` project based on a thorough review of the codebase.

## 1. Architecture & Global State Management

### Observations
- Extensive use of `public static` fields for configuration and state (e.g., `Main.prefs`, `Main.PPM`, `Data.json`, `Animations.anim`).
- `GameInstance` acts as a "God Class," managing engine initialization, input multiplexing, UI setup, and rendering logic.

### Suggestions
- **Dependency Injection**: Instead of static access, pass required dependencies (like `AssetManager`, `Skin`, `Engine`) through constructors or setters.
- **Service Locator/Container**: If full DI is too much, use a central container to hold singleton-like services.
- **State Separation**: Separate the game state (entities, world data) from the rendering and UI logic more strictly.

## 2. Asset Management & Loading Sequence

### Observations
- Loading is handled via a complex `switch (progress++)` state machine inside `ProgressAction` in `GameInstance` and `Animations`.
- Manual creation of `Texture`, `BitmapFont`, and `Sprite` objects without a unified tracking system.
- Assets are scattered and some duplicates exist (e.g., `lightingtoon - Copy.frag`).

### Suggestions
- **Use `AssetManager`**: Integrate LibGDX's `AssetManager` to handle asynchronous loading, caching, and disposal of resources.
- **Unified Loading Screen**: Create a dedicated `LoadingScreen` that uses `AssetManager.update()` to drive the progress bar, rather than a manual counter.
- **Resource Disposal**: Ensure all disposable resources are registered and disposed of correctly to prevent memory leaks, especially when switching between game instances.

## 3. Entity Component System (ECS)

### Observations
- Using `EngineNiz`, a custom fork of Ashley ECS.
- The `render(float)` method in `EngineNiz` uses a boolean flag to filter systems during the update loop.
- `Physics2dSystem` has four separate loops for different entity families, which could be unified.

### Suggestions
- **System Decoupling**: Separate logic systems (updating positions, AI) from rendering systems (drawing sprites, lights). Use the engine's built-in priority system to ensure logic runs before rendering.
- **Standardize `EngineNiz`**: If the modifications in `EngineNiz` aren't strictly necessary, consider moving back to a standard Ashley implementation to improve maintainability and compatibility with other libraries.
- **Pooling**: Ensure all components and common objects (like `Vector2` in systems) are properly pooled using `Pools` or the engine's built-in pooling to reduce GC pressure.

## 4. Action System

### Observations
- Custom `DoublyLinkedList` and `ActionList` for managing sequential/parallel entity behaviors.
- The iteration logic in `ActionList.update` is a bit fragile and relies on sentinel nodes.

### Suggestions
- **Refactor Iteration**: Use a more idiomatic way to iterate over actions, perhaps providing a custom iterator for the `DoublyLinkedList`.
- **Action Lifecycle**: Add clearer lifecycle methods or hooks for actions to handle complex state transitions.
- **Action Pooling**: Explicitly verify that all `Action` subclasses are correctly using `Pools.obtain()` and `Pools.free()`.

## 5. Error Handling & Code Quality

### Observations
- Many `GdxRuntimeException` calls use placeholder strings like `"kjhlsdk"` or `"kjl"`.
- Large methods (especially `GameInstance.create`) exceed several hundred lines.
- Magic numbers (e.g., `1f/256f`, `50`, `130`) are used throughout the physics and animation systems.

### Suggestions
- **Descriptive Errors**: Replace placeholder strings with meaningful error messages that help in debugging.
- **Method Decomposition**: Break down large initialization methods into smaller, well-named helper methods (e.g., `setupUI()`, `initializeSystems()`, `loadPlayerAssets()`).
- **Constants Class**: Move magic numbers and configuration strings (like file paths) into a centralized `Constants` or `Config` class.

## 6. Testing

### Observations
- No unit tests or integration tests were found in the codebase.

### Suggestions
- **Unit Testing**: Start by adding unit tests for utility classes (`Coord`, `DoublyLinkedList`, `FastNoise`) and individual ECS systems using a headless LibGDX backend.
- **Integration Testing**: Implement tests for the loading sequence and world generation logic.

## 7. Serialization (Kryo & Json)

### Observations
- Kryo is used for preferences and world data.
- Manual registration of classes in `Data.java`.

### Suggestions
- **Stable Registration**: Ensure Kryo class registrations are consistent (using IDs) to avoid breaking save files when adding new classes.
- **Schema Evolution**: Consider how world data will be migrated if the data structures change.

## 8. UI (Scene2D)

### Observations
- UI logic is mixed into `GameInstance`.
- Extensive use of anonymous inner classes for input handling.

### Suggestions
- **UI Screen Classes**: Move UI setup for different screens (Inventory, Main Menu, Settings) into their own classes that implement `Screen` or extend a base UI class.
- **Input Handling**: Use a more structured approach for input, possibly mapping input events to ECS components/events rather than direct logic in listeners.

## 9. Cleanup

### Observations
- Several "Copy" and "old" files in `android/assets`.
- Commented-out code blocks in many major files.

### Suggestions
- **Asset Cleanup**: Remove unused or duplicate asset files.
- **Code Cleanup**: Remove dead code and legacy comments that are no longer relevant to the current implementation.
