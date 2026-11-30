# KIX3D Math

This folder will contain the pure-KIX mathematical foundation. The initial API design uses 3D vectors (x,y,z), 4x4 column-major matrices, and radians for angles.

## Vector API (planned)

- create(x,y,z)
- add(a,b), subtract(a,b)
- scale(v,s), dot(a,b), cross(a,b)
- length(v), normalize(v)

## Matrix API (planned)

- identity()
- translation(x,y,z)
- scale(x,y,z)
- rotation_x/y/z(angleRadians)
- multiply(a,b)
- perspective(fovRadians, aspect, near, far)
- look_at(eye,target,up)

This API document is intentionally separate from implementation until the compiler syntax and runtime behaviors are verified against the pinned KIX compiler.