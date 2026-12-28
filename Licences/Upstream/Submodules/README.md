# Pinned Git submodule license copies — Alpha

These records mirror the license/notice files from the exact gitlink revisions recorded on Alpha. Original license files remain in each upstream submodule when it is initialized; these central copies ensure that the repository's legal-notice index can be reviewed without requiring a recursive clone.

| Submodule | Pinned gitlink SHA | Upstream license | Central copy |
|---|---|---|---|
| ONNX | `e1ac8e74b620bbdc7ba07f0440806bd93f651a28` | Apache-2.0; also has upstream `NOTICE` and nested `LICENSES/` directory | [LICENSE](ONNX/LICENSE), [NOTICE](ONNX/NOTICE) |
| libprotobuf-mutator | `4373c81cd7d50a65f7fbd8dc3779c0c3b1dc9d72` | Apache-2.0 | [LICENSE](libprotobuf-mutator/LICENSE) |
| Emscripten SDK | `c0bb220cb6e6f4e0fabb6f6db9efd53390ef5e56` | MIT | [LICENSE](emsdk/LICENSE) |
| Imath | `fbcfb9833fe78277299080e8700fcf749a468bb0` | BSD-3-Clause | [LICENSE.md](Imath/LICENSE.md) |
| minizip-ng | `7b2387161c542fa9f427352dcdef76097d0d692b` | zlib license | [LICENSE](minizip-ng/LICENSE) |
| pybind11 | `45fab4087eaaff234227a10cf7845e8b07f28a98` | BSD-3-Clause | [LICENSE](pybind11/LICENSE) |
| RapidJSON | `24b5e7a8b27f42fa16b96fc70aade9106cf7102f` | MIT with separate third-party component terms | [license.txt](rapidjson/license.txt) |

The SHA values above are the exact Alpha gitlink object IDs read from the repository tree, not branch names or current upstream heads. Re-run this inventory for every release commit because gitlinks may change.

## Additional obligations

- ONNX has a nested `LICENSES/` directory. Inspect and include applicable nested component licenses when distributing any ONNX code or binaries; the root Apache-2.0 license and NOTICE do not replace them.
- RapidJSON's license file describes separate third-party component terms. Preserve and review those notices for any included components.
- Emscripten SDK is a build tool; its presence in the submodule inventory does not mean it is shipped in the Android app.
- A submodule's presence does not prove that its code is compiled, linked or distributed. Reconcile the exact build graph and shipped artifacts.

These copies do not replace upstream original notices or constitute legal clearance.
