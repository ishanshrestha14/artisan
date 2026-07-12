For a real cafe with minimum operational cost, you need to switch from an "AWS Enterprise" mindset to a "Bootstrapped/Indie Hacker" mindset.
Here is exactly how you do it for under $10 to $15 a month, using a Hetzner VPS.
1. The "Minimum Cost" Production Architecture
Instead of using 10 different paid services, we will consolidate.
A. Compute: Hetzner VPS (The Core)
What to get: A Hetzner Cloud VPS (e.g., CX22 or CAX11).
Specs: 2 vCPUs, 4GB RAM, 40GB SSD.
Cost: ~€4.50 to €5.00 / month (approx. $5 - $6 USD).
Why: Hetzner offers the best price-to-performance ratio in the world. 4GB of RAM is enough to run your Spring Boot backend, Nginx, and a Postgres database simultaneously if configured correctly.
B. Database: Self-Hosted PostgreSQL (Free)
The Misconception: You mentioned Postgres cost might be high. That is only true for Managed databases like AWS RDS or Supabase Pro.
The Solution: You run Postgres in a Docker container on the exact same Hetzner VPS. It costs $0 extra.
Tip: Allocate 1GB of RAM to Postgres in your docker-compose.yml and leave the rest for Spring Boot.
C. Image Storage: Cloudflare R2 (Instead of AWS S3)
The Problem: AWS S3 charges for storage AND data egress (when users load the images). It gets expensive fast.
The Solution: Use Cloudflare R2. It is S3-compatible (your Spring Boot AWS S3 SDK will work with zero code changes).
Cost: 10 GB free forever, and $0 for egress bandwidth. After 10GB, it's just $0.015 per GB. For a bakery, the free tier will last you years.
D. Frontend Hosting: Cloudflare Pages or Vercel (Free)
Do not host the React/Next.js frontend on the Hetzner VPS.
Deploy the Next.js client to Vercel or Cloudflare Pages. Both have incredibly generous free tiers that will easily handle a cafe's traffic.
E. CDN & Security: Cloudflare (Free)
Put your Hetzner VPS IP behind Cloudflare. This gives you free SSL (HTTPS), DDoS protection, and caches your static assets, reducing the load on your VPS.
2. Monthly Cost Breakdown (Real Life Cafe)
Service
Provider
Cost (Monthly)
VPS (Backend + DB)
Hetzner (CX22 / CAX11)
~$5.50
Database
Self-hosted Postgres (on VPS)
$0.00
Image Storage
Cloudflare R2 (Free Tier)
$0.00
Frontend Hosting
Vercel / Cloudflare Pages
$0.00
Domain Name
Cloudflare / Namecheap
~$1.00 (amortized)
Transactional Email
Resend / Brevo (Free tier)
$0.00
Total Estimated Cost
~$6.50 / month
Note: Payment gateways (Stripe/eSewa) take a percentage per transaction, not a monthly fee.
3. Crucial Advice for Running this in Production
If you are doing this for a real business, you cannot afford downtime or data loss. Since you are self-hosting to save money, you must be your own DevOps.
A. Automated Backups (Non-Negotiable)
If your Hetzner VPS dies, your database dies with it.
Hetzner Backups: Enable Hetzner's automated VPS backups. It costs 20% of the VPS price (adds ~$1/month). Totally worth it.
DB Dumps: Write a simple cron job on the VPS that runs pg_dump every night and uploads the .sql file to a different Cloudflare R2 bucket or AWS S3 Glacier.
B. Spring Boot Memory Tuning
Spring Boot (Java) can be memory-hungry. On a 4GB VPS, you must restrict the JVM memory so it doesn't crash the server.
In your Dockerfile or docker-compose.yml, set the Java options:
JAVA_OPTS="-Xms512m -Xmx1500m -XX:MaxRAM=2g"
This forces Spring Boot to use a maximum of 1.5GB RAM, leaving enough for Postgres and the OS.
## Required secrets
- `JWT_SECRET` — **required**; HS256 signing secret, ≥ 32 bytes of randomness
  (e.g. `openssl rand -hex 32`). The backend refuses to start without it. Set it
  for local dev too: `export JWT_SECRET=$(openssl rand -hex 32)`.

### Payments & Orders (Phase 2)

The backend integrates Stripe (test mode) for checkout. Set these in the backend
environment (dummy defaults let the app boot and tests run without a real account):

| Variable | Purpose | Example |
|---|---|---|
| `STRIPE_SECRET_KEY` | Stripe test secret key | `sk_test_...` |
| `STRIPE_WEBHOOK_SECRET` | Signing secret for the `/api/v1/payments/stripe/webhook` endpoint | `whsec_...` |
| `STRIPE_CURRENCY` | Currency sent to Stripe (Stripe does not accept NPR) | `usd` |
| `NPR_TO_STRIPE_RATE` | NPR → `STRIPE_CURRENCY` multiplier for the demo | `0.0075` |
| `ORDERS_RESERVATION_TTL` | How long a PENDING order holds reserved stock (ISO-8601 duration) | `PT30M` |
| `ORDERS_SWEEP_INTERVAL` | Expiry-sweep cadence (ISO-8601 duration) | `PT5M` |

Stock is reserved when an order is created and released by the webhook (on
payment failure/cancellation) or by the scheduled sweep once `ORDERS_RESERVATION_TTL`
elapses. Configure the Stripe webhook to POST `payment_intent.succeeded`,
`payment_intent.payment_failed`, and `payment_intent.canceled` to
`/api/v1/payments/stripe/webhook`.
C. Monitoring & Alerts
You need to know if the site goes down before the cafe owner calls you.
Use Uptime Kuma (you can self-host it on the same Hetzner VPS via Docker). It’s free, beautiful, and can send alerts to Telegram, Discord, or Email if your bakery site goes offline.
D. Email Delivery
Do not use standard SMTP (like Gmail) to send order confirmements; they will go to spam.
Use Resend or Brevo (formerly Sendinblue). They both have free tiers (e.g., 100 emails/day) which is perfect for a local cafe. Spring Boot integrates with them easily via standard SMTP or their APIs.