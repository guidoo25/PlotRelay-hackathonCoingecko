const { test } = require('node:test');
const assert = require('node:assert/strict');
const { randomBytes, generateKeyPairSync, sign } = require('node:crypto');
const { Client } = require('pg');
const { DataSource } = require('typeorm');
const bs58 = require('bs58').default;
const { database } = require('../dist/database');
const { CatalogPass, catalogPolicy, catalogSettings } = require('../dist/premium/pass');
const { getTransactionDecoder } = require('@solana/kit');
const key = () => bs58.encode(randomBytes(32));
const secret = randomBytes(32).toString('hex');
const config = {enabled:true,recipient:key(),priceLamports:5000000,premiumIds:['pnl-ranch-v1','whale-lake-v1']};

test('pass defaults off, refuses malformed pricing and ambiguous shared files', async () => {
  const pass = new CatalogPass();
  assert.deepEqual(await pass.status(),{enabled:false,premiumIds:[]});
  await assert.rejects(pass.order('guest',true));
  assert.equal(pass.allowFile('pnl-ranch-v1.riv'),true);
  for (const patch of [{priceLamports:0},{priceLamports:0.1},{recipient:'bad'},{premiumIds:['unknown']},
    {premiumIds:['dyn-news-demo-v1']}]) assert.throws(()=>catalogPolicy({...config,...patch},secret));
  assert.throws(()=>catalogPolicy(config,''));
  const policy = catalogPolicy({...config,premiumIds:['dyn-news-demo-v1','news-flash-v1']},secret);
  assert.ok(policy.files.has('news-flash-v1.riv'));
});

test('switch hides prepared offers and protects both R2 copies when enabled', async () => {
  const pass = new CatalogPass(undefined, {optionalOwner: async () => null});
  const premiumIds = ['dyn-market-heartbeat-v1','dyn-trade-radar-v1','dyn-duck-desk-v1'];
  for (const flag of ['false','true','false']) {
    const offer = {...config, premiumIds, enabled:catalogSettings(flag).enabled};
    Object.assign(pass, {config:offer, secret, policy:catalogPolicy(offer,secret)});
    const status = await pass.status();
    if (!offer.enabled) {
      assert.deepEqual(status,{enabled:false,premiumIds:[]});
      await assert.rejects(pass.order('guest',true));
    } else {
      assert.deepEqual(status.premiumIds,premiumIds);
      assert.equal(status.owned,false);
    }
    for (const id of premiumIds) for (const suffix of ['.riv','-mosaic-v2.riv']) {
      assert.equal(pass.allowFile(id.slice(4)+suffix),!offer.enabled);
    }
    assert.equal(pass.allowFile('whale-lake-v1.riv'),true);
  }
  assert.throws(()=>catalogSettings('yes'));
});

test('a finalized SOL payment covers all current and future premium Rives for one wallet', async () => {
  const schema = 'pass_test_' + randomBytes(8).toString('hex');
  const admin = new Client({connectionString:process.env.DATABASE_URL});
  await admin.connect();
  let db;
  try {
    await admin.query('CREATE SCHEMA ' + schema);
    db = new DataSource({...database.options,schema,extra:{options:'-c search_path='+schema+',public'}});
    await db.initialize();
    await db.runMigrations();
    // WalletAuth adds this field on application startup after the historical migrations.
    await db.query('ALTER TABLE profile ADD COLUMN IF NOT EXISTS is_guest boolean NOT NULL DEFAULT false');
    const pair = generateKeyPairSync('ed25519');
    const wallet = bs58.encode(pair.publicKey.export({type:'spki',format:'der'}).subarray(-32));
    const [payer, other] = await db.query("INSERT INTO profile(wallet,name) VALUES ($1,'one'),($2,'two') RETURNING id",[wallet,key()]);
    const auth = { owner:async h=>h, optionalOwner:async h=>h };

    const rpc = {
      getGenesisHash:'wrong-network',
      getLatestBlockhash:{value:{blockhash:key(),lastValidBlockHeight:110}},
      getBlockHeight:100, getSignaturesForAddress:[],
    };
    const pass = new CatalogPass(db,auth,{call:async method=>rpc[method]});
    Object.assign(pass,{config,secret,policy:catalogPolicy(config,secret)});
    await assert.rejects(pass.order(payer.id,true),/Mainnet/);
    rpc.getGenesisHash='5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d';
    await assert.rejects(pass.order(null,true));
    await assert.rejects(pass.assertCharts(payer.id,[{visualization:'pnl-ranch-v1'}]));
    const [quote,retry]=await Promise.all([pass.order(payer.id,true),pass.order(payer.id,true)]);
    assert.deepEqual(quote,retry);
    const tx = Buffer.from(quote.transaction,'base64');
    assert.equal(tx.length,248);
    getTransactionDecoder().decode(tx);
    assert.equal(bs58.encode(tx.subarray(69,101)),wallet);
    assert.equal(bs58.encode(tx.subarray(101,133)),config.recipient);
    assert.equal(tx.readBigUInt64LE(240),5000000n);
    const sig = sign(null,tx.subarray(65),pair.privateKey);
    sig.copy(tx,1);
    rpc.getSignaturesForAddress=[{err:null,signature:bs58.encode(sig)}];
    const changed = Buffer.from(tx);
    changed[240]^=1;
    rpc.getTransaction={meta:{err:null},transaction:[changed.toString('base64'),'base64']};
    assert.equal((await pass.order(payer.id,false)).owned,false);
    rpc.getTransaction.transaction[0]=tx.toString('base64');
    rpc.getTransaction.meta.err='failed';
    assert.equal((await pass.order(payer.id,false)).owned,false);
    rpc.getTransaction.meta.err=null;
    assert.equal((await pass.order(payer.id,false)).owned,true);
    assert.deepEqual(await pass.order(payer.id,true),{owned:true});
    const {ticket} = await pass.status(payer.id);
    assert.equal(pass.allowFile('pnl-ranch-v1-mosaic-v2.riv',ticket),true);
    assert.equal(pass.allowFile('pnl-ranch-v1.riv',ticket+'0'),false);
    assert.equal(pass.allowFile('whale-lake-v1.riv'),false);
    assert.equal(pass.allowFile('balance-v1.riv'),true);
    pass.policy=catalogPolicy({...config,premiumIds:[...config.premiumIds,'news-flash-v1','dyn-news-demo-v1']},secret);
    await pass.assertFrame(payer.id,'dyn-news-demo-v1');
    await pass.assertCharts(payer.id,[{visualization:'whale-lake-v1'}]);
    await assert.rejects(pass.assertFrame(other.id,'dyn-news-demo-v1'));
    assert.equal((await pass.status(other.id)).owned,false);
    assert.equal((await db.query('SELECT count(*) AS count FROM catalog_pass'))[0].count,'1');
  } finally {
    if(db?.isInitialized) await db.destroy();
    await admin.query('DROP SCHEMA IF EXISTS '+schema+' CASCADE');
    await admin.end();
  }
});
