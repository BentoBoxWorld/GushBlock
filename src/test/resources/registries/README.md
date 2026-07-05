# MockBukkit registry shim

`registry_key_class_relation.json` shadows the same-path resource inside
mockbukkit-v26.1.2. MockBukkit has no 26.2 release yet, and Paper 26.2 added
two registries (`minecraft:sulfur_cube_archetype`, `minecraft:zombie_nautilus_variant`)
that make `RegistryAccessMock` throw on boot when compiled against the 26.2 API.
Because `target/test-classes` precedes the MockBukkit jar on the classpath, this
patched copy (original 42 entries + the 2 new ones) wins.

Delete this directory when a MockBukkit build for 26.2+ is released.
