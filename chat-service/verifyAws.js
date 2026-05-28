require('dotenv').config({ path: '../.env' });
const { DynamoDBClient, ListTablesCommand } = require('@aws-sdk/client-dynamodb');
const { S3Client, ListBucketsCommand, PutObjectCommand, GetObjectCommand, DeleteObjectCommand } = require('@aws-sdk/client-s3');

const region = process.env.AWS_REGION;
const credentials = {
  accessKeyId: process.env.AWS_ACCESS_KEY_ID,
  secretAccessKey: process.env.AWS_SECRET_ACCESS_KEY,
};
const BUCKETS = ['ecommerce-product-images2-zora', 'ecommerce-pool-zora', 'ecommerce-chat-service-zora'];

(async () => {
  console.log('Region:', region, '| Key:', (process.env.AWS_ACCESS_KEY_ID || '').slice(0, 8) + '...');
  const s3 = new S3Client({ region, credentials });

  console.log('\n--- S3 ListBuckets ---');
  const lb = await s3.send(new ListBucketsCommand({}));
  console.log(lb.Buckets.map(b => b.Name).join('\n'));

  console.log('\n--- S3 write/read/delete test mỗi bucket ---');
  for (const Bucket of BUCKETS) {
    const Key = `__healthcheck/${Date.now()}.txt`;
    try {
      await s3.send(new PutObjectCommand({ Bucket, Key, Body: 'ok' }));
      await s3.send(new GetObjectCommand({ Bucket, Key }));
      await s3.send(new DeleteObjectCommand({ Bucket, Key }));
      console.log(`  OK   ${Bucket}  (put/get/delete đều được)`);
    } catch (e) {
      console.log(`  FAIL ${Bucket}  -> ${e.name}: ${e.message}`);
    }
  }

  console.log('\n--- DynamoDB ListTables ---');
  const ddb = new DynamoDBClient({ region, credentials });
  const lt = await ddb.send(new ListTablesCommand({}));
  const chat = lt.TableNames.filter(n => n.startsWith('chat_'));
  console.log('Bảng chat_* hiện có (' + chat.length + '/10):', chat.length ? chat.join(', ') : '(chưa có bảng nào)');
})().catch(e => { console.error('FATAL', e.name, e.message); process.exit(1); });
