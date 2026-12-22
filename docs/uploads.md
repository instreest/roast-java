File uploads
============

Multipart requests (`multipart/form-data`, the format of HTML forms with files) are not read unless they are
enabled, because an upload without limits can fill the disk or the memory of the server.

```java
multipart(MultipartOptions.create());   // before the first route

post("/upload", (request, response) -> {
    Part file = request.part("file");   // jakarta.servlet.http.Part, null if the form had no such field
    try (InputStream content = file.getInputStream()) {
        Files.copy(content, target.resolve(UUID.randomUUID().toString()));
    }
    return "Stored " + file.getSize() + " bytes";
});
```

`request.parts()` returns all parts, files and fields. The other fields of the form are also available as
`request.queryParams(name)`.

Do not use `file.getSubmittedFileName()` as the name of a file on the server without checking it: the client chooses
it, and it can contain a path.

Limits
------

| Option | Default | |
|---|---|---|
| `maxFileSize(long)` | 10 MiB | the largest size of one file, `-1` for no limit |
| `maxRequestSize(long)` | 20 MiB | the largest size of the request, all files and fields together; `-1` for no limit |
| `location(Path)` | `java.io.tmpdir` | the directory files are stored in while the request is handled |
| `fileSizeThreshold(int)` | 0 | the size from which a part is written to the directory instead of being kept in memory |

```java
multipart(MultipartOptions.create().maxFileSize(1_000_000).maxRequestSize(5_000_000).location(Path.of("/var/tmp/uploads")));
```

The options become the `MultipartConfigElement` of Jakarta Servlet.

What happens when
-----------------

| | |
|---|---|
| A file or the request is larger than the limit | `413 Content Too Large` |
| The request is not a multipart request, or it cannot be parsed | `400 Bad Request` |
| Multipart requests are not enabled | `request.part(...)` throws an `IllegalStateException` that says how to enable them (`500`) |
| The server cannot store a file (disk full, directory not writable) | `500`, and the cause is logged as an error |
| The request has been handled | the container deletes the files it stored; copy what has to be kept |

The Servlet API does not say how a container reports an exceeded limit, so roast-java recognises it by the message of
the exception. With a container that words it differently the request is answered with `400` or `500` instead of `413`.

The rest of a request that failed in this way is not read, so the server closes the connection. The response says so with
`Connection: close` (HTTP/1.1), and the client uses a new connection for its next request.

The container reads the whole form as soon as a field is read. The answers are therefore the same when a filter or a
route calls `request.queryParams(...)` before `request.part(...)`, for example to check a CSRF token.

External containers
-------------------

`multipart(...)` configures the embedded server only. In an external container the limits belong to the servlet the
requests are mapped to, see [Deploying to an external container](./external-container.md). `request.part(...)` and
`request.parts()` work the same way.
