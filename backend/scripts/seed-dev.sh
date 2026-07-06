#!/usr/bin/env bash
# Dev-only catalog seeder for The Artisan Crust. NEVER run against production.
#
# Prereqs: backend running with a bootstrap admin, plus curl + jq.
#   docker compose up -d
#   cd backend && JWT_SECRET=$(openssl rand -hex 32) \
#     ADMIN_EMAIL=admin@artisan.local ADMIN_PASSWORD=admin12345 \
#     JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home \
#     ./mvnw spring-boot:run
# Then:
#   ADMIN_EMAIL=admin@artisan.local ADMIN_PASSWORD=admin12345 ./backend/scripts/seed-dev.sh
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
: "${ADMIN_EMAIL:?Set ADMIN_EMAIL (bootstrap admin email)}"
: "${ADMIN_PASSWORD:?Set ADMIN_PASSWORD (bootstrap admin password)}"
command -v jq >/dev/null || { echo "jq is required (brew install jq)"; exit 1; }

echo "Logging in as $ADMIN_EMAIL at $BASE_URL..."
TOKEN=$(curl -sf -X POST "$BASE_URL/api/v1/auth/login" \
  -H 'Content-Type: application/json' \
  -d "{\"email\":\"$ADMIN_EMAIL\",\"password\":\"$ADMIN_PASSWORD\"}" | jq -r .token) ||
  { echo "Login failed — is the backend up with the bootstrap admin configured?"; exit 1; }

AUTH=(-H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json')

# category <slug> <name> <description> <imageUrl>  -> prints category id
category() {
  local slug=$1 name=$2 desc=$3 img=$4 id
  if id=$(curl -sf "$BASE_URL/api/v1/categories/$slug" | jq -r .id); then
    echo "  category $name exists (id $id)" >&2
  else
    id=$(curl -sf -X POST "$BASE_URL/api/v1/admin/categories" "${AUTH[@]}" \
      -d "$(jq -n --arg n "$name" --arg d "$desc" --arg i "$img" \
            '{name:$n,description:$d,imageUrl:$i}')" | jq -r .id)
    echo "  created category $name (id $id)" >&2
  fi
  echo "$id"
}

# product <categoryId> <slug> <name> <price> <stock> <desc> <ingredients> <allergens> <imageUrl>
product() {
  local cat=$1 slug=$2 name=$3 price=$4 stock=$5 desc=$6 ingr=$7 allg=$8 img=$9 id
  if curl -sf "$BASE_URL/api/v1/products/$slug" >/dev/null; then
    echo "  product $name exists — skipping" >&2
    return 0
  fi
  id=$(curl -sf -X POST "$BASE_URL/api/v1/admin/products" "${AUTH[@]}" \
    -d "$(jq -n --arg n "$name" --arg d "$desc" --argjson p "$price" \
          --argjson c "$cat" --argjson s "$stock" --arg in "$ingr" --arg al "$allg" \
          '{name:$n,description:$d,price:$p,categoryId:$c,stockQuantity:$s,ingredients:$in,allergens:$al}')" \
    | jq -r .id)
  curl -sf -X POST "$BASE_URL/api/v1/admin/products/$id/images" "${AUTH[@]}" \
    -d "$(jq -n --arg u "$img" --arg a "$name" \
          '{url:$u,altText:$a,sortOrder:0,primary:true}')" >/dev/null
  echo "  created product $name (id $id)" >&2
}

U="https://images.unsplash.com"

echo "Seeding categories..."
BREADS=$(category breads "Breads" "Naturally leavened loaves, baked dark and crackly." "$U/photo-1509440159596-0249088772ff?w=1200&q=80")
PASTRIES=$(category pastries "Pastries" "Laminated, buttery, and gone by noon." "$U/photo-1555507036-ab1f4038808a?w=1200&q=80")
CAKES=$(category cakes "Cakes" "Celebration cakes and everyday slices." "$U/photo-1578985545062-69928b1d9587?w=1200&q=80")
COOKIES=$(category cookies "Cookies" "Crisp edges, soft middles." "$U/photo-1499636136210-6f4ee915583e?w=1200&q=80")

echo "Seeding products..."
product "$BREADS" country-sourdough "Country Sourdough" 450 12 \
  "A 48-hour fermented boule with a deep amber crust and open, tangy crumb." \
  "Stoneground wheat flour, water, sea salt, sourdough culture" "Gluten" \
  "$U/photo-1509440159596-0249088772ff?w=1200&q=80"
product "$BREADS" baguette-tradition "Baguette Tradition" 200 20 \
  "Slim, blistered, and shatteringly crisp — baked twice daily." \
  "Wheat flour, water, salt, yeast" "Gluten" \
  "$U/photo-1586444248902-2f64eddc13df?w=1200&q=80"
product "$BREADS" olive-focaccia "Olive Focaccia" 350 8 \
  "Dimpled, olive-studded, and soaked in cold-pressed olive oil." \
  "Wheat flour, olives, olive oil, rosemary, sea salt, yeast" "Gluten" \
  "$U/photo-1509440159596-0249088772ff?w=1200&q=80"
product "$PASTRIES" butter-croissant "Butter Croissant" 180 24 \
  "Twenty-seven layers of laminated butter, honey-gold and airy." \
  "Wheat flour, butter, milk, sugar, yeast, salt" "Gluten, dairy" \
  "$U/photo-1555507036-ab1f4038808a?w=1200&q=80"
product "$PASTRIES" pain-au-chocolat "Pain au Chocolat" 220 18 \
  "Croissant dough wrapped around two batons of dark chocolate." \
  "Wheat flour, butter, dark chocolate, milk, sugar, yeast" "Gluten, dairy, may contain soy" \
  "$U/photo-1555507036-ab1f4038808a?w=1200&q=80"
product "$PASTRIES" cinnamon-roll "Cinnamon Roll" 250 0 \
  "Sticky spiral of Saigon cinnamon under cream-cheese glaze." \
  "Wheat flour, butter, cinnamon, brown sugar, cream cheese" "Gluten, dairy" \
  "$U/photo-1509365465985-25d11c17e812?w=1200&q=80"
product "$CAKES" chocolate-truffle-cake "Chocolate Truffle Cake" 1800 4 \
  "Three layers of devil's food with 70% dark ganache." \
  "Dark chocolate, cream, butter, eggs, flour, sugar, cocoa" "Gluten, dairy, egg" \
  "$U/photo-1578985545062-69928b1d9587?w=1200&q=80"
product "$CAKES" vanilla-birthday-cake "Vanilla Birthday Cake" 1500 5 \
  "Madagascar vanilla sponge with mascarpone buttercream." \
  "Flour, eggs, butter, sugar, mascarpone, vanilla bean" "Gluten, dairy, egg" \
  "$U/photo-1464349095431-e9a21285b5f3?w=1200&q=80"
product "$CAKES" lemon-drizzle-loaf "Lemon Drizzle Loaf" 900 6 \
  "Buttery loaf soaked in sharp lemon syrup." \
  "Flour, butter, eggs, sugar, lemon zest and juice" "Gluten, dairy, egg" \
  "$U/photo-1464349095431-e9a21285b5f3?w=1200&q=80"
product "$COOKIES" chocolate-chip-cookies-box-of-6 "Chocolate Chip Cookies (box of 6)" 400 30 \
  "Brown-butter dough, dark chocolate chunks, flaky salt." \
  "Flour, butter, dark chocolate, brown sugar, eggs, sea salt" "Gluten, dairy, egg" \
  "$U/photo-1499636136210-6f4ee915583e?w=1200&q=80"
product "$COOKIES" oatmeal-raisin-cookies-box-of-6 "Oatmeal Raisin Cookies (box of 6)" 380 15 \
  "Chewy oats, plump raisins, warm spice." \
  "Oats, flour, butter, raisins, cinnamon, eggs" "Gluten, dairy, egg" \
  "$U/photo-1499636136210-6f4ee915583e?w=1200&q=80"
product "$COOKIES" almond-biscotti-box-of-8 "Almond Biscotti (box of 8)" 420 10 \
  "Twice-baked, espresso-ready, packed with toasted almonds." \
  "Flour, almonds, eggs, sugar, orange zest" "Gluten, egg, tree nuts" \
  "$U/photo-1499636136210-6f4ee915583e?w=1200&q=80"

echo "Seed complete."
echo "Products in catalog: $(curl -sf "$BASE_URL/api/v1/products?size=1" | jq -r .totalElements)"
