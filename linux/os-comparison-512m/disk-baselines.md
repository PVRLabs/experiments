# Disk baselines

Compare allocated filesystem bytes across each guest's mounted root, boot and
EFI filesystems. Count each device once. These figures represent used space
inside the guests. The virtual disks have the same nominal capacity.

| Guest | Base OS used, MiB | Basis |
| --- | ---: | --- |
| Alpine | 164.9 | Base root plus the retained boot partition reading |
| Debian | 773.3 | Base root plus the retained EFI partition reading |
| Ubuntu | 2,469.6 | Base root adjusted for the kernel upgrade, plus post-upgrade boot and EFI |

These are reconstructed base figures. Each original base capture recorded root
only. Alpine combines 140,500,992 root bytes with 31,646 KiB on its separate
boot partition. Debian combines 801,554,432 root bytes with 9,116 KiB on EFI.
Ubuntu combines 2,165,460,992 base root bytes with the 265,351,168-byte root
increase observed across its late kernel upgrade, then adds the post-upgrade
152,137,728-byte boot and 6,578,688-byte EFI readings. Ubuntu kept both kernels.
Its root adjustment can include contemporaneous log and package metadata growth.
The later Alpine and Debian boot readings can likewise differ from their
original base state.

For the seeded stack, the runner captures current allocated usage after the
first successful scrapes and before idle or traffic. It subtracts allocated
blocks for identified smoke and earlier run directories, earlier experiment
database directories, duplicate deployment staging, PGDG index files and the
current sampler tools. The fresh seeded database and current StatLite history
are included. Old and new database directories share PostgreSQL WAL and system
catalogs. The adjusted value retains that shared space and ordinary system
logs and metadata. Raw and adjusted readings and every exclusion are recorded
in `seeded-disk.json`. The same basis at the extension boundary goes into
`end-disk.json`, so run growth can be reported separately.

The first official run on each guest provides the seeded-stack checkpoint.

| Guest | Run | Raw seeded MiB | Adjusted seeded MiB | Above reconstructed base, MiB |
| --- | --- | ---: | ---: | ---: |
| Alpine | `official_a1` | 784.5 | 578.1 | 413.2 |
| Debian | `official_d1` | 1,433.7 | 1,401.1 | 627.8 |
| Ubuntu | `official_u1` | 3,191.6 | 3,146.5 | 677.0 |
