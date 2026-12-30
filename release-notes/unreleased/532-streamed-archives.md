### Streamed archive transformations

Both `ZipInputStream.transform` overloads now call the transformer only for
`.class` entries, matching `ZipFile.transform`. Earlier versions also passed
resources to the callback. If you used it to rewrite service descriptors or
other resources, move that work to a separate resource processing step.

Reading continues past signature entries. Existing class digests in the new
manifest are recomputed from the output bytes. This does not sign the result.
Archives containing class digests require temporary disk space for a staged ZIP.
