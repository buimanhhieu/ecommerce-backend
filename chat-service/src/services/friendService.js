const https = require('https');
const http = require('http');
const conversationModel = require('../models/conversationModel');
const messageModel = require('../models/messageModel');
const { publishNewMessage } = require('./notificationService');
const { getIO } = require('../config/socket');

const _rawUserServiceUrl = process.env.USER_SERVICE_URL || 'http://localhost:8082';
const USER_SERVICE_URL = _rawUserServiceUrl.startsWith('http') ? _rawUserServiceUrl : `http://${_rawUserServiceUrl}`;

const _rawAuthServiceUrl = process.env.AUTH_SERVICE_URL || 'http://localhost:8081';
const AUTH_SERVICE_URL = _rawAuthServiceUrl.startsWith('http') ? _rawAuthServiceUrl : `http://${_rawAuthServiceUrl}`;

/**
 * HTTP GET helper (supports http and https).
 */
const httpGet = (url) =>
  new Promise((resolve, reject) => {
    const lib = url.startsWith('https') ? https : http;
    lib.get(url, (res) => {
      let data = '';
      res.on('data', (chunk) => { data += chunk; });
      res.on('end', () => {
        if (res.statusCode >= 400) {
          const err = new Error(`HTTP ${res.statusCode}`);
          err.statusCode = res.statusCode;
          return reject(err);
        }
        try { resolve(JSON.parse(data)); }
        catch (e) { reject(e); }
      });
    }).on('error', reject);
  });

/**
 * Search for a user by email:
 * 1. Auth-service (always has emails from registration) → get userId
 * 2. User-service → get profile by userId (may not have email yet for old users)
 */
const searchUserByEmail = async (email) => {
  // Step 1: resolve userId from auth-service
  const authData = await httpGet(
    `${AUTH_SERVICE_URL}/auth/internal/user-by-email?email=${encodeURIComponent(email)}`
  );
  const userId = authData.id;

  // Step 2: get profile from user-service (best-effort; fall back to auth data)
  try {
    const profile = await httpGet(`${USER_SERVICE_URL}/users/${userId}`);
    return { ...profile, email: profile.email || authData.email };
  } catch (_) {
    // Profile not created yet in user-service
    return { id: userId, email: authData.email };
  }
};

/**
 * Get or create a conversation between two users.
 * Priority: existing DIRECT → existing PRODUCT (reuse, avoid duplicates) → create new DIRECT.
 */
const getOrCreateDirectConversation = async (user1Id, user2Id) => {
  // 1. Existing DIRECT conversation
  let conv = await conversationModel.findExistingDirectConversation(user1Id, user2Id);
  if (conv) return conv;
  conv = await conversationModel.findExistingDirectConversation(user2Id, user1Id);
  if (conv) return conv;

  // 2. Reuse existing PRODUCT conversation (buyer→seller direction)
  const user1Convs = await conversationModel.getConversationsByUser(user1Id);
  const productAsUser1 = user1Convs.find((c) => c.sellerId === user2Id);
  if (productAsUser1) return productAsUser1;

  // 3. Reuse existing PRODUCT conversation (seller→buyer direction — user2 is buyer)
  const user2Convs = await conversationModel.getConversationsByUser(user2Id);
  const productAsUser2 = user2Convs.find((c) => c.sellerId === user1Id);
  if (productAsUser2) {
    // Return from user1's perspective if the record exists
    const user1Record = user1Convs.find((c) => c.conversationId === productAsUser2.conversationId);
    if (user1Record) return user1Record;
    // user1 has no record yet for this conv (seller side) — create DIRECT instead
  }

  // 4. No existing conversation — create new DIRECT
  return conversationModel.createDirectConversation(user1Id, user2Id);
};

/**
 * Send a friend request:
 * 1. Get or create DIRECT conversation
 * 2. Set friendshipStatus = PENDING on both records
 * 3. Send a FRIEND_REQUEST message
 */
const sendFriendRequest = async (fromUserId, toUserId, senderRole) => {
  const conversation = await getOrCreateDirectConversation(fromUserId, toUserId);
  const conversationId = conversation.conversationId;

  // Only allow sending if status is NONE
  const fromRecord = await conversationModel.getUserConversationRecord(fromUserId, conversationId);
  if (fromRecord && fromRecord.friendshipStatus && fromRecord.friendshipStatus !== 'NONE') {
    return { conversation, alreadySent: true };
  }

  await conversationModel.updateFriendshipStatus(conversationId, fromUserId, toUserId, 'PENDING');

  const message = await messageModel.createMessage({
    conversationId,
    senderId: fromUserId,
    senderRole: senderRole || 'USER',
    type: 'FRIEND_REQUEST',
    content: JSON.stringify({ fromUserId, toUserId }),
  });

  await conversationModel.updateDirectLastMessage(conversationId, fromUserId, toUserId, message);

  try {
    const io = getIO();
    io.to(conversationId).emit('new_message', { message });
    io.to(`user:${toUserId}`).emit('new_notification', {
      conversationId,
      fromUserId,
      preview: 'Đã gửi lời mời kết bạn',
      type: 'FRIEND_REQUEST',
      timestamp: message.SK,
    });
  } catch (_) {}

  publishNewMessage({
    toUserId,
    fromUserId,
    conversationId,
    preview: 'Đã gửi lời mời kết bạn',
    type: 'FRIEND_REQUEST',
  });

  return { conversation, message };
};

/**
 * Accept a friend request:
 * 1. Update friendshipStatus = ACCEPTED on both records
 * 2. Send a FRIEND_ACCEPT message
 */
const acceptFriendRequest = async (userId, conversationId, senderRole) => {
  const userRecord = await conversationModel.getUserConversationRecord(userId, conversationId);
  if (!userRecord) throw new Error('Conversation not found');

  const otherUserId = userRecord.sellerId; // the other participant

  await conversationModel.updateFriendshipStatus(conversationId, userId, otherUserId, 'ACCEPTED');

  const message = await messageModel.createMessage({
    conversationId,
    senderId: userId,
    senderRole: senderRole || 'USER',
    type: 'FRIEND_ACCEPT',
    content: JSON.stringify({ fromUserId: otherUserId, toUserId: userId }),
  });

  await conversationModel.updateDirectLastMessage(conversationId, userId, otherUserId, message);

  try {
    const io = getIO();
    io.to(conversationId).emit('new_message', { message });
    io.to(`user:${otherUserId}`).emit('new_notification', {
      conversationId,
      fromUserId: userId,
      preview: 'Đã chấp nhận lời mời kết bạn',
      type: 'FRIEND_ACCEPT',
      timestamp: message.SK,
    });
  } catch (_) {}

  publishNewMessage({
    toUserId: otherUserId,
    fromUserId: userId,
    conversationId,
    preview: 'Đã chấp nhận lời mời kết bạn',
    type: 'FRIEND_ACCEPT',
  });

  return { message };
};

/**
 * Get all accepted friends — any conversation (DIRECT or PRODUCT) with friendshipStatus = ACCEPTED.
 */
const getFriends = async (userId) => {
  const convs = await conversationModel.getConversationsByUser(userId);
  return convs.filter((c) => c.friendshipStatus === 'ACCEPTED');
};

module.exports = {
  searchUserByEmail,
  getOrCreateDirectConversation,
  sendFriendRequest,
  acceptFriendRequest,
  getFriends,
};
