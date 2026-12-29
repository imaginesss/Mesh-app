const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_001";
const WORKER_UID = "worker_002";
const STRANGER_UID = "stranger_999";
const BIZ_ID = "biz_mesh_01";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function baseBusiness(created, members = [OWNER_UID]) {
  return {
    name: "Sanguchería Central",
    category: "Restaurante",
    phone: "987654321",
    address: "Av. Larco 123, Miraflores",
    currency: "PEN",
    ownerUid: OWNER_UID,
    memberUids: members,
    createdAt: created,
    updatedAt: created,
  };
}

test("Unauthenticated user cannot read or write businesses", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("businesses").get());
  await assertFails(
    db.collection("businesses").doc(BIZ_ID).set(baseBusiness(new Date(Date.now() - 1000)))
  );
});

test("Owner can create, update, and query business; stranger is denied", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(ownerDb.collection("businesses").doc(BIZ_ID).set(baseBusiness(now)));
  await assertSucceeds(
    ownerDb.collection("businesses").where("memberUids", "array-contains", OWNER_UID).get()
  );
  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).update({
      name: "Sanguchería Central Miraflores",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Stranger cannot read, list unfiltered, or update
  await assertFails(strangerDb.collection("businesses").doc(BIZ_ID).get());
  await assertFails(strangerDb.collection("businesses").get());
  await assertFails(
    strangerDb.collection("businesses").doc(BIZ_ID).update({
      name: "Hackeado",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Extra field (@DocumentId 'id') must be rejected
  await assertFails(
    ownerDb.collection("businesses").doc("biz_bad").set({
      id: "biz_bad",
      ...baseBusiness(now),
    })
  );
});

test("Authorized worker can create sale and record payment; voided sale is locked", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc(BIZ_ID).set(
      baseBusiness(created, [OWNER_UID, WORKER_UID])
    );
  });

  const workerDb = testEnv.authenticatedContext(WORKER_UID).firestore();
  const saleRef = workerDb.collection("businesses").doc(BIZ_ID).collection("sales").doc("sale_1");

  await assertSucceeds(
    saleRef.set({
      businessId: BIZ_ID,
      customerId: "cust_1",
      customerName: "María Quispe",
      items: [{ productId: "p1", name: "Pollo a la brasa", qty: 2, unitPrice: 25, unitCost: 14 }],
      total: 50,
      totalCost: 28,
      paidAmount: 20,
      saleType: "CREDITO",
      paymentMethod: "YAPE",
      status: "ACTIVA",
      workerUid: WORKER_UID,
      workerName: "Carlos Cajero",
      occurredAtMillis: Date.now() - 4000,
      ownerUid: OWNER_UID,
      memberUids: [OWNER_UID, WORKER_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial payment updates paidAmount on ACTIVA sale
  await assertSucceeds(
    saleRef.update({
      paidAmount: 50,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Void sale with reason
  await assertSucceeds(
    saleRef.update({
      status: "ANULADA",
      voidReason: "Cliente canceló pedido",
      voidedByUid: WORKER_UID,
      voidedByName: "Carlos Cajero",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: ANULADA sale cannot be modified again
  await assertFails(
    saleRef.update({
      paidAmount: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // List query aligned with whereArrayContains("memberUids", uid) succeeds
  await assertSucceeds(
    workerDb.collection("businesses").doc(BIZ_ID).collection("sales")
      .where("memberUids", "array-contains", WORKER_UID).get()
  );

  // Stranger cannot list sales
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  await assertFails(
    strangerDb.collection("businesses").doc(BIZ_ID).collection("sales")
      .where("memberUids", "array-contains", WORKER_UID).get()
  );
});

test("Cash session closes cleanly and locks terminal state; future timestamp rejected", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc(BIZ_ID).set(baseBusiness(created, [OWNER_UID]));
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const sessRef = ownerDb.collection("businesses").doc(BIZ_ID).collection("cash_sessions").doc("sess_1");

  await assertFails(
    sessRef.set({
      businessId: BIZ_ID,
      status: "ABIERTA",
      openingCash: 100,
      openingYape: 50,
      openedByUid: OWNER_UID,
      openedByName: "Ana",
      openedAtMillis: Date.now(),
      ownerUid: OWNER_UID,
      memberUids: [OWNER_UID],
      createdAt: new Date(Date.now() + 60000), // Future timestamp must fail
      updatedAt: created,
    })
  );

  await assertSucceeds(
    sessRef.set({
      businessId: BIZ_ID,
      status: "ABIERTA",
      openingCash: 100,
      openingYape: 50,
      openedByUid: OWNER_UID,
      openedByName: "Ana",
      openedAtMillis: Date.now() - 5000,
      ownerUid: OWNER_UID,
      memberUids: [OWNER_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    sessRef.update({
      status: "CERRADA",
      expectedCash: 250,
      expectedYape: 120,
      countedCash: 248,
      countedYape: 120,
      closedByUid: OWNER_UID,
      closedByName: "Ana",
      closedAtMillis: Date.now() - 1000,
      closingNote: "Diferencia de S/ 2.00 en sencillo",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot reopen or edit a closed session
  await assertFails(
    sessRef.update({
      status: "ABIERTA",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Invitation email spoofing is blocked when email_verified is false", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc(BIZ_ID).set(baseBusiness(created, [OWNER_UID]));
    await ctx.firestore().collection("invitations").doc("inv_1").set({
      businessId: BIZ_ID,
      businessName: "Sanguchería Central",
      email: "cajero@negocio.pe",
      role: "CAJERO",
      status: "PENDIENTE",
      invitedByUid: OWNER_UID,
      invitedByName: "Ana",
      ownerUid: OWNER_UID,
      memberUids: [OWNER_UID],
      createdAt: created,
      updatedAt: created,
    });
  });

  const spoofedDb = testEnv.authenticatedContext(STRANGER_UID, {
    email: "cajero@negocio.pe",
    email_verified: false,
  }).firestore();
  await assertFails(spoofedDb.collection("invitations").doc("inv_1").get());

  const verifiedDb = testEnv.authenticatedContext(WORKER_UID, {
    email: "cajero@negocio.pe",
    email_verified: true,
  }).firestore();
  await assertSucceeds(verifiedDb.collection("invitations").doc("inv_1").get());
  await assertSucceeds(
    verifiedDb.collection("invitations").doc("inv_1").update({
      status: "ACEPTADA",
      acceptedByUid: WORKER_UID,
      acceptedByName: "Carlos",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
