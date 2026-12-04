# KIX3D — foundational 3D library

KIX3D is an in-language 3D library for KIX. This first stage deliberately starts with reusable math primitives before adding a rendering backend.

## Planned layers

- `math/`: vectors, matrices, transforms, projection helpers.
- `render/`: software rasterizer/backend boundary (planned; not yet implemented).
- `scene/`: meshes, camera, scene objects (planned).
- `input/`: controls (planned).

## Status

**Stage 0:** library structure and math API planning.

No rendering backend is implemented yet. KIX's available runtime/display primitives and exact struct/array semantics must be confirmed before selecting the backend. This repository's editor targets Android ARMv7 and runs compiled KIX programs through its native runner; a graphics backend must fit that execution model.

## Next stages

1. Implement and test Vector3 operations using confirmed KIX syntax.
2. Implement Matrix4 and transformations.
3. Projection, viewport mapping and clipping.
4. Software triangle rasterizer and depth buffer.
5. Android display surface integration.
6. Camera, meshes, textures, lighting.

The library aims to keep game-facing code in KIX and avoid Unity/Godot/Unreal dependencies.
