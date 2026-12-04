# Putting AedesAlert online (Render)

AedesAlert is a Java server that must keep running, so it is deployed as a Docker container.
The `Dockerfile` in this folder compiles the code, runs the missing-week checks, and starts the server.

## 1. Test the container on your computer (Docker Desktop)

Open a terminal in this folder (the one with `Dockerfile`), then run:

```
docker build -t aedesalert .
docker run --rm -p 8080:8080 aedesalert
```

Open http://localhost:8080. Press Ctrl+C in the terminal to stop it. If the build fails, the message shows which
check or compile step failed.

## 2. Deploy on Render (free)

1. Go to https://render.com and sign in with GitHub.
2. Click **New**, then **Web Service**, and pick the `jobinee/AedesAlert` repository.
3. Render detects the `Dockerfile`. Make sure the language or runtime says **Docker** and the branch is **main**.
4. Choose the **Free** instance type, then click **Create Web Service**.
5. Wait for the first build (a few minutes). Your link appears at the top, for example `https://aedesalert.onrender.com`.

No environment variables are needed: Render sets `PORT` itself, and `App.java` uses it.
Every push to `main` redeploys the site automatically.

## Things to know about the free plan

- **It sleeps after 15 minutes without visitors.** The next visit takes about a minute to wake it. Open the link a
  minute before a demo.
- **Changes made on the website are not kept.** Records added, resident reports, scenarios and settings changed online
  are lost when the service sleeps or redeploys, and the site goes back to what is in GitHub. To change the
  starting data, edit the files in `aedesalert_website/data/` and push.
- **Health worker login** uses the DummyJSON test service (`emilys` / `emilyspass`). To use the offline accounts
  instead, set `auth.provider=local` in `aedesalert_website/config.properties` and push.
