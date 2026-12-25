# Upstream licence and notice catalogue

This directory preserves the independent licence texts and bundled third-party notices for the 25 upstream tool projects used or evaluated by Director X. Each project has its own folder and its own licence record(s); do not merge different projects' legal terms into a single generic licence.

Original upstream source trees under `third_party/` remain authoritative for copyright notices, exceptions, transitive dependencies and file-specific terms. This collection is a central distribution copy and index, not blanket licence clearance.

FFmpeg includes LGPL and optional GPL licence texts. The licence applicable to a distributed build depends on the exact enabled components and external libraries. Review the build configuration before release.

Keep each upstream file unchanged. Keep project-level attribution records in sync:
- [Upstream notices](../../Notices/README.md)
- [Upstream acknowledgements](../../Acknowledgements/README.md)
- [Director X notice](../../Notices/DirectorX/NOTICE.md)
- [Director X acknowledgement](../../Acknowledgements/DirectorX/ACKNOWLEDGEMENT.md)

The project-level licence for Director X-authored material is preserved at `../DirectorX/LICENSE`. It does not replace any upstream licence. Model-weight rights are reviewed separately under `../Models/`.
