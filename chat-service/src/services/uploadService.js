const { PutObjectCommand, DeleteObjectCommand } = require('@aws-sdk/client-s3');
const { s3Client, S3_BUCKET } = require('../config/s3');
const { v4: uuidv4 } = require('uuid');

const uploadFile = async (file, conversationId) => {
  const timestamp = Date.now();
  const uuid = uuidv4();
  const filename = file.originalname.replace(/\s+/g, '_');
  const key = `chat-media/${conversationId}/${timestamp}_${uuid}_${filename}`;

  await s3Client.send(
    new PutObjectCommand({
      Bucket: S3_BUCKET,
      Key: key,
      Body: file.buffer,
      ContentType: file.mimetype,
    })
  );

  const url = `https://${S3_BUCKET}.s3.${process.env.AWS_REGION || 'ap-southeast-2'}.amazonaws.com/${key}`;
  return url;
};

const deleteFile = async (fileUrl) => {
  try {
    const url = new URL(fileUrl);
    const key = url.pathname.slice(1); // remove leading '/'
    await s3Client.send(new DeleteObjectCommand({
      Bucket: S3_BUCKET,
      Key: key,
    }));
  } catch (err) {
    console.error('S3 delete failed:', err.message);
    // Don't throw — recall should still succeed even if S3 delete fails
  }
};

module.exports = { uploadFile, deleteFile };
