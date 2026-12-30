### Optimized scheduled thread pools

Booster now rejects negative core pool sizes with `IllegalArgumentException`,
matching `ScheduledThreadPoolExecutor`. Earlier versions of
`newOptimizedScheduledThreadPool` silently changed a negative size to one.
Check computed pool sizes before upgrading, especially when subtracting a
reserved worker count.

Optimized scheduled pools use one core worker when given zero. Idle workers
can still time out. Naming-only transformations keep a requested size of zero.

See [#417](https://github.com/didi/booster/issues/417).
