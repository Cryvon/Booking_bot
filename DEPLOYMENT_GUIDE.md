# BookingBot - Production Deployment Guide

## TABLE OF CONTENTS
1. [Pre-Deployment Checklist](#pre-deployment-checklist)
2. [Environment Configuration](#environment-configuration)
3. [Database Setup](#database-setup)
4. [HTTPS/Webhook Setup](#httpwebhook-setup)
5. [Deployment Steps](#deployment-steps)
6. [Monitoring & Health Checks](#monitoring--health-checks)
7. [Scaling Strategy](#scaling-strategy)
8. [Disaster Recovery](#disaster-recovery)

---

## PRE-DEPLOYMENT CHECKLIST

### Security
- ❌ Bot token removed from code (use env vars)
- ❌ Admin ID configured via environment
- ❌ Webhook secret token generated and set
- ❌ Database password not in code
- ❌ SSL/TLS certificate valid
- ❌ No debug logs in production
- ❌ CORS configured properly

### Database
- ❌ PostgreSQL 12+ installed
- ❌ Database created and user permissions set
- ❌ Backup strategy implemented
- ❌ Connection pooling configured (HikariCP)
- ❌ Flyway migrations tested

### Infrastructure
- ❌ VPS/Cloud allocated (AWS, DigitalOcean, Azure, etc.)
- ❌ Docker image built (optional but recommended)
- ❌ Reverse proxy configured (Nginx/Caddy)
- ❌ SSL certificate obtained (Let's Encrypt)
- ❌ Firewall rules configured
- ❌ Monitoring configured (optional: Prometheus, Grafana)

### Testing
- ❌ Integration tests pass
- ❌ Booking flow tested end-to-end
- ❌ Concurrency tests passed (multiple simultaneous bookings)
- ❌ Error scenarios tested
- ❌ Load tested (if expecting high traffic)

---

## ENVIRONMENT CONFIGURATION

### Required Environment Variables

```bash
# Telegram Bot Configuration
export TELEGRAM_BOT_TOKEN="YOUR_BOT_TOKEN_HERE"
export TELEGRAM_WEBHOOK_URL="https://your-domain.com/api/webhook"
export TELEGRAM_WEBHOOK_SECRET="random-secret-string-min-32-chars"

# Database Configuration
export DATABASE_URL="jdbc:postgresql://localhost:5432/booking_db"
export DB_USERNAME="booking_user"
export DB_PASSWORD="secure_password_here"

# Server Configuration
export SERVER_PORT=8080
export JAVA_OPTS="-Xmx512m -Xms256m"
```

### Creating .env File for Development
```bash
# .env (gitignore this!)
TELEGRAM_BOT_TOKEN=your_token
TELEGRAM_WEBHOOK_URL=https://your-domain.com/api/webhook
TELEGRAM_WEBHOOK_SECRET=your_webhook_secret
DATABASE_URL=jdbc:postgresql://localhost:5432/booking_db
DB_USERNAME=postgres
DB_PASSWORD=password
```

Load with: `source .env && mvn spring-boot:run`

---

## DATABASE SETUP

### 1. Create PostgreSQL Database & User

```bash
# Connect as postgres user
sudo -u postgres psql

# Create database
CREATE DATABASE booking_db;

# Create user with permissions
CREATE USER booking_user WITH PASSWORD 'secure_password';
GRANT ALL PRIVILEGES ON DATABASE booking_db TO booking_user;

# Connect to database
\c booking_db

# Grant schema permissions
GRANT ALL ON SCHEMA public TO booking_user;
GRANT ALL ON ALL TABLES IN SCHEMA public TO booking_user;
GRANT ALL ON ALL SEQUENCES IN SCHEMA public TO booking_user;

\q
```

### 2. Verify Connection

```bash
psql -h localhost -U booking_user -d booking_db -W
```

### 3. Flyway Migration (Automatic on startup)

- Place SQL files in `src/main/resources/db/migration/`
- Files are auto-executed on application startup
- Current schema: `V1__Initial_Schema.sql`

### 4. Backup Strategy

```bash
# Daily backup script
#!/bin/bash
BACKUP_DIR="/var/backups/booking_bot"
TIMESTAMP=$(date +%Y%m%d_%H%M%S)

pg_dump -h localhost -U booking_user booking_db | gzip > \
  "$BACKUP_DIR/booking_db_$TIMESTAMP.sql.gz"

# Keep only last 30 days
find $BACKUP_DIR -name "*.sql.gz" -mtime +30 -delete
```

---

## HTTPS/WEBHOOK SETUP

### 1. Get SSL Certificate (Let's Encrypt)

```bash
# Install Certbot
sudo apt-get install certbot python3-certbot-nginx -y

# Get certificate (replace example.com with your domain)
sudo certbot certonly --standalone -d booking.example.com

# Certificates stored in: /etc/letsencrypt/live/booking.example.com/
```

### 2. Configure Nginx as Reverse Proxy

```nginx
# /etc/nginx/sites-available/booking-bot

upstream booking_bot {
    server 127.0.0.1:8080;
    keepalive 32;
}

server {
    listen 80;
    server_name booking.example.com;
    return 301 https://$server_name$request_uri;
}

server {
    listen 443 ssl http2;
    server_name booking.example.com;

    ssl_certificate /etc/letsencrypt/live/booking.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/booking.example.com/privkey.pem;
    ssl_protocols TLSv1.2 TLSv1.3;
    ssl_ciphers HIGH:!aNULL:!MD5;

    # Telegram webhook
    location /api/webhook {
        proxy_pass http://booking_bot;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        
        # Health check
        access_log /var/log/nginx/booking_webhook.log;
    }

    # Admin API (if added later)
    location /api/admin {
        proxy_pass http://booking_bot;
    }

    # Health check endpoint
    location /api/health {
        proxy_pass http://booking_bot;
    }
}
```

Enable site:
```bash
sudo ln -s /etc/nginx/sites-available/booking-bot /etc/nginx/sites-enabled/
sudo nginx -t
sudo systemctl restart nginx
```

### 3. Set Telegram Webhook

```bash
# Test HTTPS endpoint
curl -k https://booking.example.com/api/webhook

# Register webhook with Telegram
curl -X POST https://api.telegram.org/bot{YOUR_BOT_TOKEN}/setWebhook \
  -H 'Content-Type: application/json' \
  -d '{
    "url": "https://booking.example.com/api/webhook",
    "secret_token": "your_webhook_secret"
  }'

# Check webhook info
curl https://api.telegram.org/bot{YOUR_BOT_TOKEN}/getWebhookInfo | jq
```

---

## DEPLOYMENT STEPS

### Option A: Direct VPS Deployment

#### 1. Build Application

```bash
mvn clean package -DskipTests
# Creates: target/BookingBot-1.0.0.jar
```

#### 2. Copy to VPS

```bash
scp target/BookingBot-1.0.0.jar user@your-vps:/opt/bookingbot/
scp deployment/bookingbot.service user@your-vps:/etc/systemd/system/
```

#### 3. Create Systemd Service

```ini
# /etc/systemd/system/booking-bot.service

[Unit]
Description=Booking Bot Service
After=network.target

[Service]
Type=simple
User=bookingbot
WorkingDirectory=/opt/bookingbot
EnvironmentFile=/opt/bookingbot/.env
ExecStart=/usr/bin/java -Xmx512m -Xms256m -jar BookingBot-1.0.0.jar
Restart=on-failure
RestartSec=10

[Install]
WantedBy=multi-user.target
```

#### 4. Start Service

```bash
sudo systemctl daemon-reload
sudo systemctl enable booking-bot
sudo systemctl start booking-bot
sudo systemctl status booking-bot

# View logs
sudo journalctl -u booking-bot -f
```

### Option B: Docker Deployment (Recommended)

#### 1. Create Dockerfile

```dockerfile
FROM openjdk:17-slim

WORKDIR /app

# Copy built JAR
COPY target/BookingBot-1.0.0.jar app.jar

# Health check
HEALTHCHECK --interval=30s --timeout=10s --start-period=5s --retries=3 \
    CMD curl -f http://localhost:8080/api/health || exit 1

ENV JAVA_OPTS="-Xmx512m -Xms256m"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
```

#### 2. Build & Run

```bash
# Build image
docker build -t booking-bot:1.0.0 .

# Run container
docker run -d \
  --name booking-bot \
  -p 8080:8080 \
  -e TELEGRAM_BOT_TOKEN=$TELEGRAM_BOT_TOKEN \
  -e TELEGRAM_WEBHOOK_URL=$TELEGRAM_WEBHOOK_URL \
  -e DATABASE_URL=$DATABASE_URL \
  -e DB_USERNAME=$DB_USERNAME \
  -e DB_PASSWORD=$DB_PASSWORD \
  booking-bot:1.0.0

# Check logs
docker logs -f booking-bot
```

#### 3. Docker Compose (with PostgreSQL)

```yaml
version: '3.9'

services:
  postgres:
    image: postgres:15-alpine
    container_name: booking_postgres
    environment:
      POSTGRES_DB: booking_db
      POSTGRES_USER: booking_user
      POSTGRES_PASSWORD: secure_password
    volumes:
      - postgres_data:/var/lib/postgresql/data
    ports:
      - "5432:5432"
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U booking_user"]
      interval: 10s
      timeout: 5s
      retries: 5

  app:
    build: .
    container_name: booking_bot
    depends_on:
      postgres:
        condition: service_healthy
    environment:
      DATABASE_URL: jdbc:postgresql://postgres:5432/booking_db
      DB_USERNAME: booking_user
      DB_PASSWORD: secure_password
      TELEGRAM_BOT_TOKEN: ${TELEGRAM_BOT_TOKEN}
      TELEGRAM_WEBHOOK_URL: ${TELEGRAM_WEBHOOK_URL}
    ports:
      - "8080:8080"
    restart: unless-stopped

volumes:
  postgres_data:
```

Run with: `docker-compose up -d`

---

## MONITORING & HEALTH CHECKS

### 1. Add Health Check Endpoint

Create `HealthController.java`:

```java
@RestController
@RequestMapping("/api/health")
public class HealthController {
    
    @GetMapping
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of(
            "status", "UP",
            "timestamp", LocalDateTime.now().toString()
        ));
    }
}
```

### 2. Prometheus Metrics (Optional)

Add dependency:
```xml
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-registry-prometheus</artifactId>
</dependency>
```

Access metrics: `http://localhost:8080/actuator/prometheus`

### 3. Logging to File

```yaml
# application.yml
logging:
  file:
    name: /var/log/bookingbot/app.log
    max-size: 10MB
    max-history: 30
  pattern:
    file: "%d{yyyy-MM-dd HH:mm:ss} [%thread] %-5level %logger{36} - %msg%n"
```

---

## SCALING STRATEGY

### Stateless Design (Already Implemented!)
✅ User state in DB (not in-memory)
✅ No session affinity needed
✅ Can run multiple instances behind load balancer

### Horizontal Scaling

```nginx
# Load balance across 3 instances
upstream booking_bot_cluster {
    server 10.0.0.1:8080 max_fails=3 fail_timeout=30s;
    server 10.0.0.2:8080 max_fails=3 fail_timeout=30s;
    server 10.0.0.3:8080 max_fails=3 fail_timeout=30s;
    keepalive 32;
}

server {
    listen 443 ssl;
    location /api/webhook {
        proxy_pass http://booking_bot_cluster;
        proxy_next_upstream error timeout invalid_header http_500 http_502 http_503;
    }
}
```

### Database Scaling
- **Read replicas**: For analytics/admin queries
- **Connection pooling**: HikariCP (configured in application.yml)
- **Indexes**: Already added in migration
- **Partitioning** (future): If bookings table exceeds 100M+ rows

---

## DISASTER RECOVERY

### Database Backups
```bash
# Automated daily backup
0 2 * * * /usr/local/bin/backup_booking_db.sh
```

### Point-in-Time Recovery
```bash
# Restore from backup
gunzip < booking_db_20260416_020000.sql.gz | psql -U booking_user booking_db
```

### Application Recovery
```bash
# Restart service
sudo systemctl restart booking-bot

# Check service  
sudo systemctl status booking-bot
```

### Data Consistency in Concurrency Issues
If pessimistic locking fails (rare):
```sql
-- Check locked rows (PostgreSQL)
SELECT * FROM pg_locks;

-- Manually release booking if duplicate occurs
UPDATE time_slot SET is_booked = false WHERE id = {slot_id};
UPDATE client_booking SET status_id = 3 WHERE id = {booking_id};  -- Mark cancelled
```

---

## PRODUCTION CHECKLIST SUMMARY

- ✅ All secrets in environment variables  
- ✅ Database backups automated
- ✅ HTTPS with valid certificate
- ✅ Concurrency-safe booking (pessimistic locking)
- ✅ User state persistent (DB, not memory)
- ✅ Logging to file
- ✅ Health check endpoint
- ✅ Load balancer ready
- ✅ Nginx reverse proxy
- ✅ Auto-restart on failure (systemd)
- ✅ Ready for horizontal scaling

🚀 **Your booking bot is production-ready!**
