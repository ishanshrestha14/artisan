**Project Name:** The Artisan Crust (E-Commerce & Management Platform)  
**Document Version:** 1.0  
**Date:** June 24, 2026  
**Author:** Ishan Shrestha

---

## 1. Product Overview

### 1.1 Vision

To build a comprehensive, full-stack web application for a modern bakery that provides a seamless, mouth-watering online ordering experience for customers, while equipping the bakery management with a powerful, centralized dashboard to handle operations, inventory, and order fulfillment.

### 1.2 Objectives

- Develop a responsive, high-performance client-facing storefront for browsing and ordering daily baked goods and custom cakes.
- Build a secure, role-based Admin Dashboard for bakery staff to manage products, process orders, handle custom cake requests, and view sales analytics.
- Implement secure payment gateways supporting both local (e.g., eSewa/Khalti) and international (Stripe) transactions.
- Create a scalable backend architecture using enterprise-grade technologies (Spring Boot).

---

## 2. Target Audience & User Personas

|Persona|Description|Primary Goals|
|---|---|---|
|**Local Customer**|Individuals buying daily breads, pastries, or weekend treats.|Quick browsing, easy checkout, selecting specific pickup/delivery times.|
|**Expat / Gift Sender**|Nepali diaspora ordering cakes for family back home.|Secure international payment, reliable delivery scheduling, order tracking.|
|**Custom Cake Buyer**|Customers ordering for birthdays, weddings, or events.|Easy customization flow, uploading reference images, clear communication with the baker.|
|**Admin / Owner**|The bakery owner or manager.|High-level overview of sales, managing inventory, handling custom requests, viewing reports.|
|**Staff / Baker**|Kitchen staff fulfilling orders.|Clear view of daily baking schedules, updating order statuses (e.g., "Baking", "Ready").|

---

## 3. Key User Flows

### 3.1 Standard Product Purchase Flow

1. User browses catalog -> Filters by category (e.g., Sourdough, Croissants).
2. User adds items to cart.
3. User proceeds to checkout -> Enters delivery address -> **Selects Delivery Date & 
   Time Slot**.
4. User applies promo code (optional) -> Selects payment method.
5. Payment processed -> Order confirmed -> Email/SMS receipt sent.

### 3.2 Custom Cake Order Flow

1. User selects "Custom Cakes" from the menu.
2. User configures cake: Size (1kg, 2kg), Flavor (Vanilla, Choc), Filling, Frosting.
3. User enters custom text/message for the cake.
4. User uploads a reference image for the design (optional).
5. User checks out and pays a deposit/full amount.
6. **Admin Flow:** Admin receives request -> Reviews image -> Approves/Rejects or requests changes -> Baker starts production.

### 3.3 Admin Order Fulfillment Flow

1. Admin logs into Dashboard -> Views "Pending Orders".
2. Admin verifies payment -> Changes status to "Processing/Baking".
3. Baker finishes -> Admin changes status to "Ready for Delivery/Pickup".
4. Admin assigns a delivery driver (if applicable) -> Status changes to "Out for Delivery".
5. Driver completes delivery -> Status changes to "Delivered".

---

## 4. Functional Requirements

### 4.1 Client-Side (Customer Storefront)

- **Authentication:** Sign up, Login, Forgot Password (JWT based).
- **Home Page:** Hero banner, featured products, bestsellers, testimonials.
- **Product Catalog:** Grid view, category filtering, search bar, pagination.
- **Product Details:** High-res image gallery, description, ingredients, allergen warnings, reviews/ratings.
- **Shopping Cart:** Add/remove items, update quantities, real-time price calculation.
- **Checkout & Scheduling:** Address management, **Date & Time slot picker** (crucial for bakeries to manage daily capacity), promo code input.
- **Custom Cake Builder:** Multi-step form for cake customization and image upload.
- **User Dashboard:** Order history, order tracking (live status), saved addresses, profile management.

### 4.2 Admin Dashboard (Bakery Operations)

- **Dashboard Home:** Widgets showing today's revenue, pending orders, low stock alerts, and recent orders.
- **Order Management:** Kanban board or list view of orders. Ability to update order status, print invoices/receipts, and add internal notes.
- **Product & Inventory Management:** CRUD operations for products and categories. Upload multiple images. Set stock levels and receive low-stock alerts.
- **Custom Cake Queue:** Dedicated section to view uploaded reference images, approve/reject designs, and add notes for the baker.
- **Time Slot Management:** Ability to set maximum order capacity per time slot to prevent kitchen overload.
- **User Management:** View registered customers, view their order history, block/unblock users.
- **Reports & Analytics:** Daily/Weekly/Monthly sales charts, top-selling products, revenue by payment method.

---

## 5. Non-Functional Requirements

- **Performance:** Page load time under 2 seconds. Images must be optimized and lazy-loaded.
- **Security:**
    - Passwords hashed using BCrypt.
    - Role-Based Access Control (RBAC) for Admin vs. Customer.
    - Secure API endpoints using Spring Security and JWT.
    - PCI-DSS compliant payment processing (handled via Stripe/eSewa APIs, no raw card data stored).
- **Scalability:** Stateless backend architecture to allow horizontal scaling. Database indexing on frequently queried fields (e.g., order status, product category).
- **Responsiveness:** Mobile-first design for the client storefront (80%+ of food orders happen on mobile).
- **Availability:** 99.9% uptime target during business hours.

---

## 6. Tech Stack & Architecture

_Chosen to align with enterprise standards and FAANG-level backend development._

### 6.1 Backend

- **Language:** Java 17 or 21
- **Framework:** Spring Boot 3.x
- **Security:** Spring Security, JWT (JSON Web Tokens), OAuth2 (optional for social login)
- **Data Access:** Spring Data JPA, Hibernate
- **Validation:** Jakarta Validation (Bean Validation)
- **API Documentation:** SpringDoc OpenAPI (Swagger UI)

### 6.2 Frontend

- **Client Storefront:** Next.js (React) - _Chosen for SEO and fast initial loads._
- **Admin Dashboard:** React.js (Vite) + Tailwind CSS + Shadcn UI.
- **State Management:** Zustand or Redux Toolkit (Client), React Query (Server state fetching).
- **Charts (Admin):** Recharts or Chart.js.

### 6.3 Database & Storage

- **Database:** PostgreSQL (Relational data integrity is crucial for orders/payments).
- **Caching:** Redis (For caching product catalogs and managing session/cart data).
- **File Storage:** AWS S3 or Cloudinary (For storing product images and custom cake reference photos).

### 6.4 DevOps & Tools

- **Containerization:** Docker & Docker Compose.
- **CI/CD:** GitHub Actions.
- **Version Control:** Git & GitHub.

---

## 7. High-Level Database Schema (Core Entities)

- **Users:** `id`, `email`, `password_hash`, `role` (CUSTOMER, ADMIN, STAFF), `created_at`.
- **Products:** `id`, `name`, `description`, `price`, `category_id`, `stock_quantity`, `image_urls`, `is_active`.
- **Categories:** `id`, `name`, `slug`, `image_url`.
- **Orders:** `id`, `user_id`, `total_amount`, `status` (PENDING, BAKING, READY, DELIVERED, CANCELLED), `delivery_date`, `delivery_time_slot`, `shipping_address`, `payment_status`.
- **Order_Items:** `id`, `order_id`, `product_id`, `quantity`, `unit_price`.
- **Custom_Cake_Requests:** `id`, `order_id`, `size`, `flavor`, `filling`, `message`, `reference_image_url`, `admin_notes`, `approval_status`.
- **Time_Slots:** `id`, `date`, `start_time`, `end_time`, `max_capacity`, `current_bookings`.

---

## 8. Project Roadmap & Milestones

### Phase 1: Foundation & Core Catalog (Weeks 1-3)

- Setup Spring Boot project, PostgreSQL, and Docker.
- Implement User Authentication (JWT) and Role-Based Access Control.
- Build Product and Category CRUD APIs.
- Develop the Client-side Home page and Product Catalog (with search/filter).

### Phase 2: Cart, Checkout & Order Management (Weeks 4-6)

- Implement Shopping Cart logic and API.
- Build Checkout flow with Date/Time slot selection.
- Integrate Payment Gateway (Stripe for testing, eSewa/Khalti sandbox).
- Build Admin Dashboard layout and Order Management module (List view, status updates).

### Phase 3: Advanced Bakery Features (Weeks 7-9)

- Develop the Custom Cake Builder UI and backend logic.
- Implement AWS S3 / Cloudinary integration for image uploads.
- Build the Admin "Custom Cake Approval" queue.
- Implement Email notifications (Order confirmation, Status updates) using Spring Boot Mail / SendGrid.

### Phase 4: Polish, Analytics & Deployment (Weeks 10-12)

- Build Admin Analytics dashboard (Sales charts, top products).
- Implement Redis caching for the product catalog.
- Write unit and integration tests (JUnit, Mockito).
- Setup CI/CD pipeline via GitHub Actions.
- Deploy Backend to AWS EC2 / Render, Frontend to Vercel / Netlify, and DB to AWS RDS / Supabase.

---

## 9. Future Enhancements (Out of Scope for MVP)

- **Loyalty Program:** Points system for repeat customers.
- **SMS Notifications:** Integration with Twilio for delivery updates.
- **Subscription Model:** "Bread subscription" for weekly delivery of daily staples.
- **Multi-language Support:** English and Nepali localization.
- **Driver Mobile App:** A separate lightweight app for delivery drivers to mark deliveries.

---

### 💡 Tips for your FAANG Portfolio:

Since you are targeting FAANG, when you build this, focus heavily on:

1. **Clean Architecture:** Use a proper layered architecture in Spring Boot (Controller -> Service -> Repository).
2. **Exception Handling:** Use `@ControllerAdvice` for global, standardized error responses.
3. **Database Design:** Ensure your JPA entities are optimized (use `@Transactional` correctly, avoid N+1 query problems using `JOIN FETCH` or EntityGraphs).
4. **Testing:** Write solid JUnit tests for your Service layer. FAANG interviewers love seeing well-tested code.