const { test, before, after, beforeEach } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} = require('@firebase/rules-unit-testing');
const {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  query,
  orderBy,
  getDocs,
  serverTimestamp
} = require('firebase/firestore');

const PROJECT_ID = 'gen-lang-client-0712496286';
const DATABASE_ID = 'ai-studio-android-recstudi-087066b5-508e-4e2c-ab51-9e318d0f7fab';

let testEnv;

function validBackupPayload(uid, overrides = {}) {
  return {
    userId: uid,
    displayName: 'RecStudio_20261215_1100.mp4',
    durationMs: 14500,
    sizeBytes: 2457600,
    width: 1080,
    height: 2400,
    dateAddedSec: 1797360000,
    chunkCount: 2,
    status: 'uploading',
    thumbnailBase64: 'dGh1bWJuYWlsX2pwZWdfZGF0YQ==',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

function validChunkPayload(uid, index = 0, overrides = {}) {
  return {
    userId: uid,
    chunkIndex: index,
    data: 'AAAAIGZ0eXBpc29tAAACAGlzb21pc28yYXZjMW1wNDE=',
    createdAt: serverTimestamp(),
    ...overrides
  };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync('firestore.rules', 'utf8'),
      host: '127.0.0.1',
      port: 8085
    }
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv.cleanup();
});

test('unauthenticated users are denied read and write on backups and chunks', async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  const backupRef = doc(unauthDb, 'users/alice/backups/backup_1');
  const chunkRef = doc(unauthDb, 'users/alice/backups/backup_1/chunks/chunk_000');

  await assertFails(getDoc(backupRef));
  await assertFails(setDoc(backupRef, validBackupPayload('alice')));
  await assertFails(getDoc(chunkRef));
  await assertFails(setDoc(chunkRef, validChunkPayload('alice', 0)));
});

test('owner can create backup, upload chunks, mark ready, query, and delete', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore(DATABASE_ID);
  const backupRef = doc(aliceDb, 'users/alice/backups/backup_1');

  await assertSucceeds(setDoc(backupRef, validBackupPayload('alice')));

  const chunk0Ref = doc(aliceDb, 'users/alice/backups/backup_1/chunks/chunk_000');
  const chunk1Ref = doc(aliceDb, 'users/alice/backups/backup_1/chunks/chunk_001');
  await assertSucceeds(setDoc(chunk0Ref, validChunkPayload('alice', 0)));
  await assertSucceeds(setDoc(chunk1Ref, validChunkPayload('alice', 1)));

  await assertSucceeds(
    updateDoc(backupRef, {
      status: 'ready',
      updatedAt: serverTimestamp()
    })
  );

  const backupsQuery = query(
    collection(aliceDb, 'users/alice/backups'),
    orderBy('createdAt', 'desc')
  );
  const backupsSnap = await assertSucceeds(getDocs(backupsQuery));
  assert.equal(backupsSnap.size, 1);
  assert.equal(backupsSnap.docs[0].data().status, 'ready');

  const chunksQuery = query(
    collection(aliceDb, 'users/alice/backups/backup_1/chunks'),
    orderBy('chunkIndex', 'asc')
  );
  const chunksSnap = await assertSucceeds(getDocs(chunksQuery));
  assert.equal(chunksSnap.size, 2);
  assert.equal(chunksSnap.docs[0].data().chunkIndex, 0);
  assert.equal(chunksSnap.docs[1].data().chunkIndex, 1);

  await assertSucceeds(deleteDoc(chunk0Ref));
  await assertSucceeds(deleteDoc(chunk1Ref));
  await assertSucceeds(deleteDoc(backupRef));
});

test('cross-user read, write, spoofed userId, and delete are denied', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext('bob').firestore(DATABASE_ID);

  await assertSucceeds(
    setDoc(doc(aliceDb, 'users/alice/backups/backup_1'), validBackupPayload('alice'))
  );
  await assertSucceeds(
    setDoc(doc(aliceDb, 'users/alice/backups/backup_1/chunks/chunk_000'), validChunkPayload('alice', 0))
  );

  // Bob cannot read or delete Alice's backup or chunk
  await assertFails(getDoc(doc(bobDb, 'users/alice/backups/backup_1')));
  await assertFails(getDoc(doc(bobDb, 'users/alice/backups/backup_1/chunks/chunk_000')));
  await assertFails(deleteDoc(doc(bobDb, 'users/alice/backups/backup_1')));

  // Bob cannot spoof Alice's userId in Bob's collection
  await assertFails(
    setDoc(doc(bobDb, 'users/bob/backups/spoof'), validBackupPayload('alice'))
  );
  await assertFails(
    setDoc(doc(bobDb, 'users/bob/backups/spoof/chunks/chunk_000'), validChunkPayload('alice', 0))
  );
});

test('schema validation rejects malformed backups, oversized clips, extra fields, and immutable mutations', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore(DATABASE_ID);
  const backupRef = doc(aliceDb, 'users/alice/backups/backup_bad');

  // Extra field rejected
  await assertFails(
    setDoc(backupRef, validBackupPayload('alice', { extraField: 'nope' }))
  );

  // Empty displayName rejected
  await assertFails(
    setDoc(backupRef, validBackupPayload('alice', { displayName: '' }))
  );

  // Oversized clip (> 12 MB) rejected
  await assertFails(
    setDoc(backupRef, validBackupPayload('alice', { sizeBytes: 15_000_000 }))
  );

  // Invalid status rejected
  await assertFails(
    setDoc(backupRef, validBackupPayload('alice', { status: 'corrupted' }))
  );

  // Create valid backup, then verify immutable createdAt cannot be tampered with
  await assertSucceeds(setDoc(backupRef, validBackupPayload('alice')));
  await assertFails(
    updateDoc(backupRef, {
      createdAt: new Date(0),
      updatedAt: serverTimestamp()
    })
  );

  // Empty chunk data rejected
  await assertFails(
    setDoc(
      doc(aliceDb, 'users/alice/backups/backup_bad/chunks/chunk_000'),
      validChunkPayload('alice', 0, { data: '' })
    )
  );
});
