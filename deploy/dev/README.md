# Development API deployment

1. Copy `account-api-dev.env.example` to `account-api-dev.env` on the server.
2. Fill in the development-only database username and password.
3. Confirm that `mysql-dev` listens on port `3307` inside the `dev-ntw` Docker network.
4. Create the log directory with write permission for the container user.
5. Start or update the API.

```sh
mkdir -p logs
sudo chown 10001:10001 logs
chmod 750 logs

docker compose pull account-api
docker compose up -d account-api
docker compose logs --tail=100 account-api
```

Follow the live application log with `docker compose logs -f --tail=100 account-api`.
Docker retains up to five 10 MiB JSON log files for this container.

Spring Boot also writes `logs/account-api.log`. Rolled files are compressed under
`logs/archive/` when the active file reaches 10 MiB or the date changes. File logs
are retained for up to 30 days with a total cap of 1 GiB.

The `account-api-dev.env` file must remain on the server. Restrict it so that only the server account can read it.
