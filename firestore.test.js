const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_customer_1";
const BOB_UID = "bob_customer_2";
const ADMIN_UID = "admin_user_1";
const ADMIN_EMAIL = "pirdiansyahrizka@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowMinus(ms = 1000) {
  return new Date(Date.now() - ms);
}

function sampleProduct(overrides = {}) {
  const ts = nowMinus(5000);
  return {
    name: "RP Aero Wireless Headphones",
    description: "Active noise cancelling studio headphones.",
    category: "Audio",
    priceIdr: 1499000,
    originalPriceIdr: 1899000,
    stock: 25,
    imageUrl: "https://images.unsplash.com/photo-1505740420928-5e560c06d30e",
    rating: 4.8,
    reviewCount: 142,
    featured: true,
    active: true,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function sampleOrder(userId, overrides = {}) {
  const ts = nowMinus(2000);
  return {
    userId,
    orderNumber: "RP-20261214-0001",
    customerName: "Alice",
    customerEmail: "alice@example.com",
    items: [
      {
        productId: "prod_1",
        productName: "RP Aero Wireless Headphones",
        unitPriceIdr: 1499000,
        quantity: 1,
      },
    ],
    subtotalIdr: 1499000,
    discountIdr: 0,
    shippingCostIdr: 0,
    taxIdr: 164890,
    totalIdr: 1663890,
    promoCode: "",
    shippingMethod: "STANDARD",
    recipientName: "Alice Pratama",
    recipientPhone: "081234567890",
    shippingAddressLine: "Jl. Sudirman No. 45",
    shippingCity: "Jakarta Selatan",
    shippingPostalCode: "12190",
    paymentMethod: "MIDTRANS_SNAP",
    paymentStatus: "PENDING_PAYMENT",
    orderStatus: "PENDING",
    midtransToken: "",
    midtransRedirectUrl: "",
    trackingNumber: "",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any RP SHOP collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("products").where("active", "==", true).get());
  await assertFails(unauth.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("products").doc("prod_1").set(sampleProduct()));
});

test("User profile isolation and RBAC privilege escalation prevention", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ts = nowMinus();

  // Alice can create her customer profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      role: "customer",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice CANNOT self-assign role = admin
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: nowMinus(500),
    })
  );

  // Alice CANNOT create a profile with role = admin
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      role: "admin",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob CANNOT read Alice's PII profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Spoofed unverified admin email CANNOT write products or escalate
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(spoofAdminDb.collection("products").doc("prod_spoof").set(sampleProduct()));
});

test("Admin can manage products; customers can only read active products", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(adminDb.collection("products").doc("prod_1").set(sampleProduct({ active: true })));
  await assertSucceeds(adminDb.collection("products").doc("prod_hidden").set(sampleProduct({ active: false })));

  // Customer cannot create or delete products
  await assertFails(aliceDb.collection("products").doc("prod_2").set(sampleProduct()));
  await assertFails(aliceDb.collection("products").doc("prod_1").delete());

  // Customer filtered query matches allow list (active == true)
  await assertSucceeds(aliceDb.collection("products").where("active", "==", true).get());
  // Unfiltered product query rejected for non-admin
  await assertFails(aliceDb.collection("products").get());
  // Admin unfiltered query succeeds
  await assertSucceeds(adminDb.collection("products").get());
});

test("Cart & wishlist persistence: owner-only, product existence check, and cross-user denial", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("products").doc("prod_1").set(sampleProduct());
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowMinus();

  // Valid cart add
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("prod_1").set({
      userId: ALICE_UID,
      productId: "prod_1",
      productName: "RP Aero Wireless Headphones",
      productCategory: "Audio",
      productImageUrl: "https://images.unsplash.com/photo-1505740420928-5e560c06d30e",
      unitPriceIdr: 1499000,
      quantity: 2,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Orphaned product rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("missing_prod").set({
      userId: ALICE_UID,
      productId: "missing_prod",
      productName: "Ghost",
      productCategory: "Audio",
      productImageUrl: "",
      unitPriceIdr: 10000,
      quantity: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update on cart quantity
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("prod_1").update({
      quantity: 3,
      updatedAt: nowMinus(200),
    })
  );

  // Wishlist add + list
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wishlist").doc("prod_1").set({
      userId: ALICE_UID,
      productId: "prod_1",
      productName: "RP Aero Wireless Headphones",
      productCategory: "Audio",
      productImageUrl: "https://images.unsplash.com/photo-1505740420928-5e560c06d30e",
      priceIdr: 1499000,
      createdAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("cart").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("wishlist").get());

  // Bob cannot read or mutate Alice's cart or wishlist
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cart").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("wishlist").doc("prod_1").delete());
});

test("Orders: customer creation, tracking privacy, cancellation, and admin status progression", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  // Customer cannot create pre-paid or pre-delivered order
  await assertFails(
    aliceDb.collection("orders").doc("ord_bad").set(sampleOrder(ALICE_UID, { paymentStatus: "PAID" }))
  );

  // Valid customer order create
  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_1").set(sampleOrder(ALICE_UID))
  );

  // Filtered list succeeds; unfiltered list fails for customer
  await assertSucceeds(aliceDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("orders").get());

  // Cross-user isolation
  await assertFails(bobDb.collection("orders").doc("ord_1").get());
  await assertFails(bobDb.collection("orders").where("userId", "==", ALICE_UID).get());

  // Customer cannot arbitrarily mark own order DELIVERED
  await assertFails(
    aliceDb.collection("orders").doc("ord_1").update({
      orderStatus: "DELIVERED",
      updatedAt: nowMinus(100),
    })
  );

  // Admin can update paymentStatus, orderStatus, and trackingNumber
  await assertSucceeds(
    adminDb.collection("orders").doc("ord_1").update({
      paymentStatus: "PAID",
      orderStatus: "SHIPPED",
      trackingNumber: "JNE-RP-998877",
      updatedAt: nowMinus(100),
    })
  );
});
