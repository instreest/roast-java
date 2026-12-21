Cookies
=======

Cookie attributes
-----------------

The attributes of a cookie are given as cookie options. Only the attributes that are set are written.

```java
response.cookie("theme", "dark",
                CookieOptions.create().path("/").maxAge(3600).secure(true).httpOnly(true).sameSite(SameSite.LAX));
```

| Option | `Set-Cookie` attribute |
|---|---|
| `path(String)` | `Path` |
| `domain(String)` | `Domain` |
| `maxAge(int)` | `Max-Age`, in seconds. Without it the cookie ends with the browser session |
| `secure(boolean)` | `Secure` |
| `httpOnly(boolean)` | `HttpOnly` |
| `sameSite(SameSite)` | `SameSite=Strict`, `Lax` or `None` |
| `attribute(String, String)` | any other attribute, e.g. `attribute("Partitioned", "")` |

`SameSite=None` needs `secure(true)`: browsers reject the cookie otherwise, so `response.cookie` throws an
`IllegalArgumentException`.

`response.cookie(name, value)` and the other short overloads are unchanged and write no attributes. They do not set
`HttpOnly` or `SameSite`; use cookie options for cookies that carry anything sensitive. The overloads with five or
more positional parameters are deprecated in favour of cookie options.

A browser only removes a cookie when the path and the domain match the ones the cookie was set with. Pass the same
options:

```java
CookieOptions theme = CookieOptions.create().path("/").secure(true).sameSite(SameSite.LAX);

response.cookie("theme", "dark", theme);
response.removeCookie("theme", theme);
```

The options are passed to the cookie API of Jakarta Servlet (`Cookie.setAttribute`), so they work with the embedded
server and in an external container.

The session cookie
------------------

The session cookie of the embedded server is `HttpOnly` and `SameSite=Lax`, and it is `Secure` when the request is.
Its name and attributes can be changed before the first route is declared:

```java
sessionCookie(CookieOptions.create().secure(true).sameSite(SameSite.STRICT));
sessionCookie("SID", CookieOptions.create().maxAge(1800));   // also sets the name, the default is JSESSIONID
```

Attributes that are not set keep their default. In an external container the session cookie is configured in
`web.xml`, see [Deploying to an external container](./external-container.md).
