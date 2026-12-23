# tend-proxy — the second hostname for the same worker

`tend.abdullah684u.workers.dev` and `glasstodo.abdullah684u.workers.dev` are two
names for the same app. A `*.workers.dev` hostname belongs to one script, and a
script has one name, so there is no way to give the existing worker a second
hostname. This small worker passes every request through to the real one with a
service binding, so the page, `/todos`, `/auth/login` and the rest behave the
same on both names, with one copy of the code and one set of secrets.

Deploy (from this directory):

```
CLOUDFLARE_API_TOKEN=... CLOUDFLARE_ACCOUNT_ID=... npx wrangler@4 deploy
```

The binding points at the `glasstodo` script. If the app is ever redeployed under
the name `tend`, delete this proxy and deploy the real code there instead.
