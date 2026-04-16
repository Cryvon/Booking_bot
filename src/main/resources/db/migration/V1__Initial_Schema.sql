CREATE TABLE service (
                         id SMALLSERIAL PRIMARY KEY,
                         name VARCHAR(255) NOT NULL,
                         description TEXT,
                         duration_minutes INTEGER NOT NULL,
                         price NUMERIC(10,2) NOT NULL,
                         is_active BOOLEAN NOT NULL DEFAULT TRUE,
                         version INTEGER NOT NULL DEFAULT 0,          -- ← Add this line
                         created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                         updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);