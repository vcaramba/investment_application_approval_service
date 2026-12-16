-- Default Spring Security JDBC schema, adapted to PostgreSQL.
-- Do not put demo identities or passwords in production migrations.
CREATE TABLE users (
    username VARCHAR(120) PRIMARY KEY,
    password VARCHAR(255) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE authorities (
    username VARCHAR(120) NOT NULL REFERENCES users(username),
    authority VARCHAR(50) NOT NULL,
    PRIMARY KEY (username, authority)
);
