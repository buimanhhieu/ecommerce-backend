const {
  PutCommand,
  QueryCommand,
  GetCommand,
  UpdateCommand,
} = require("@aws-sdk/lib-dynamodb");
const { docClient } = require("../config/dynamodb");
const { v4: uuidv4 } = require("uuid");
const { ScanCommand } = require("@aws-sdk/lib-dynamodb");

const TABLE = process.env.DYNAMODB_TABLE_CONVERSATIONS || "chat_conversations";
const TTL_DAYS = 30;

const getTTL = () => Math.floor(Date.now() / 1000) + TTL_DAYS * 24 * 60 * 60;

const createConversation = async ({ userId, sellerId, productId }) => {
  const conversationId = uuidv4();
  const now = Date.now();

  const item = {
    PK: `USER#${userId}`,
    SK: `CONV#${conversationId}`,
    conversationId,
    sellerId,
    userId,
    productId: productId || null,
    lastMessage: "",
    lastMessageAt: now,
    unreadUser: 0,
    unreadSeller: 0,
    ttl: getTTL(),
    GSI1PK: `SELLER#${sellerId}`,
    GSI1SK: `CONV#${conversationId}`,
  };

  await docClient.send(new PutCommand({ TableName: TABLE, Item: item }));
  return item;
};

const findExistingConversation = async ({ userId, sellerId, productId }) => {
  const result = await docClient.send(
    new QueryCommand({
      TableName: TABLE,
      KeyConditionExpression: "PK = :pk AND begins_with(SK, :skPrefix)",
      FilterExpression:
        "sellerId = :sellerId" +
        (productId ? " AND productId = :productId" : ""),
      ExpressionAttributeValues: {
        ":pk": `USER#${userId}`,
        ":skPrefix": "CONV#",
        ":sellerId": sellerId,
        ...(productId ? { ":productId": productId } : {}),
      },
    }),
  );
  return result.Items && result.Items.length > 0 ? result.Items[0] : null;
};

const getConversationsByUser = async (userId) => {
  const result = await docClient.send(
    new QueryCommand({
      TableName: TABLE,
      KeyConditionExpression: "PK = :pk AND begins_with(SK, :skPrefix)",
      ExpressionAttributeValues: {
        ":pk": `USER#${userId}`,
        ":skPrefix": "CONV#",
      },
      ScanIndexForward: false,
    }),
  );
  return (result.Items || []).filter(
    (c) => !(c.deletedBy || []).includes(userId),
  );
};

const getConversationsBySeller = async (sellerId) => {
  const result = await docClient.send(
    new QueryCommand({
      TableName: TABLE,
      IndexName: "GSI1",
      KeyConditionExpression: "GSI1PK = :pk AND begins_with(GSI1SK, :skPrefix)",
      ExpressionAttributeValues: {
        ":pk": `SELLER#${sellerId}`,
        ":skPrefix": "CONV#",
      },
      ScanIndexForward: false,
    }),
  );
  return (result.Items || []).filter(
    (c) => !(c.deletedBy || []).includes(sellerId),
  );
};

const getConversationById = async (conversationId) => {
  const result = await docClient.send(
    new QueryCommand({
      TableName: TABLE,
      IndexName: "GSI1",
      KeyConditionExpression: "GSI1PK = begins_with(GSI1PK, :prefix)",
      FilterExpression: "conversationId = :convId",
      ExpressionAttributeValues: {
        ":prefix": "SELLER#",
        ":convId": conversationId,
      },
      Limit: 1,
    }),
  );

  if (result.Items && result.Items.length > 0) {
    return result.Items[0];
  }
  return null;
};

const scanConversationById = async (conversationId) => {
  let lastKey = undefined;
  do {
    const params = {
      TableName: TABLE,
      FilterExpression: "conversationId = :convId",
      ExpressionAttributeValues: { ":convId": conversationId },
    };
    if (lastKey) params.ExclusiveStartKey = lastKey;
    const result = await docClient.send(new ScanCommand(params));
    if (result.Items && result.Items.length > 0) return result.Items[0];
    lastKey = result.LastEvaluatedKey;
  } while (lastKey);
  return null;
};

const updateLastMessage = async (conversation, message) => {
  const isFromUser = message.senderRole === "USER";

  await docClient.send(
    new UpdateCommand({
      TableName: TABLE,
      Key: { PK: conversation.PK, SK: conversation.SK },
      UpdateExpression:
        "SET lastMessage = :msg, lastMessageAt = :ts, #ttl = :ttl, deletedBy = :emptyList" +
        (isFromUser
          ? ", unreadSeller = unreadSeller + :one"
          : ", unreadUser = unreadUser + :one"),
      ExpressionAttributeNames: {
        "#ttl": "ttl",
      },
      ExpressionAttributeValues: {
        ":msg": (message.content || "").substring(0, 100),
        ":ts": Date.now(),
        ":ttl": getTTL(),
        ":one": 1,
        ":emptyList": [],
      },
    }),
  );
};

const resetUnread = async (conversation, role) => {
  const field = role === "USER" ? "unreadUser" : "unreadSeller";
  await docClient.send(
    new UpdateCommand({
      TableName: TABLE,
      Key: { PK: conversation.PK, SK: conversation.SK },
      UpdateExpression: `SET ${field} = :zero`,
      ExpressionAttributeValues: { ":zero": 0 },
    }),
  );
};

const deleteConversation = async (conversationId, userId) => {
  const conv = await scanConversationById(conversationId);
  if (!conv) return;
  const { UpdateCommand } = require("@aws-sdk/lib-dynamodb");

  const currentDeletedBy = conv.deletedBy || [];
  if (!currentDeletedBy.includes(userId)) {
    currentDeletedBy.push(userId);
  }

  const clearedAtField = `clearedAt_${userId.replace(/[^a-zA-Z0-9_]/g, "")}`;

  await docClient.send(
    new UpdateCommand({
      TableName: TABLE,
      Key: { PK: conv.PK, SK: conv.SK },
      UpdateExpression: "SET deletedBy = :db, #clearedAt = :ts",
      ExpressionAttributeNames: { "#clearedAt": clearedAtField },
      ExpressionAttributeValues: { ":db": currentDeletedBy, ":ts": Date.now() },
    }),
  );
};

// ── DIRECT conversation helpers ──────────────────────────────────────────────

/**
 * Get a specific user's conversation record using GetItem (fast, O(1)).
 */
const getUserConversationRecord = async (userId, conversationId) => {
  const result = await docClient.send(
    new GetCommand({
      TableName: TABLE,
      Key: { PK: `USER#${userId}`, SK: `CONV#${conversationId}` },
    })
  );
  return result.Item || null;
};

/**
 * Create a DIRECT (friend) conversation — stores TWO records so each user
 * can find it via getConversationsByUser.
 */
const createDirectConversation = async (user1Id, user2Id) => {
  const conversationId = uuidv4();
  const now = Date.now();
  const base = {
    conversationId,
    lastMessage: "",
    lastMessageAt: now,
    unreadUser: 0,
    ttl: getTTL(),
    conversationType: "DIRECT",
    friendshipStatus: "NONE",
  };
  await Promise.all([
    docClient.send(new PutCommand({
      TableName: TABLE,
      Item: { PK: `USER#${user1Id}`, SK: `CONV#${conversationId}`, ...base, userId: user1Id, sellerId: user2Id },
    })),
    docClient.send(new PutCommand({
      TableName: TABLE,
      Item: { PK: `USER#${user2Id}`, SK: `CONV#${conversationId}`, ...base, userId: user2Id, sellerId: user1Id },
    })),
  ]);
  return { conversationId, ...base, userId: user1Id, sellerId: user2Id };
};

/** Find an existing DIRECT conversation between two users (from user1's perspective). */
const findExistingDirectConversation = async (user1Id, user2Id) => {
  const result = await docClient.send(
    new QueryCommand({
      TableName: TABLE,
      KeyConditionExpression: "PK = :pk AND begins_with(SK, :skPrefix)",
      FilterExpression: "sellerId = :sellerId AND conversationType = :type",
      ExpressionAttributeValues: {
        ":pk": `USER#${user1Id}`,
        ":skPrefix": "CONV#",
        ":sellerId": user2Id,
        ":type": "DIRECT",
      },
    })
  );
  return result.Items && result.Items.length > 0 ? result.Items[0] : null;
};

/**
 * Update last message on BOTH participant records of a DIRECT conversation.
 * Increments unreadUser only on the recipient's record.
 */
const updateDirectLastMessage = async (conversationId, senderId, recipientId, message) => {
  const now = Date.now();
  const preview = typeof message.content === "string" ? message.content.substring(0, 100) : "";
  await Promise.all([
    docClient.send(new UpdateCommand({
      TableName: TABLE,
      Key: { PK: `USER#${senderId}`, SK: `CONV#${conversationId}` },
      UpdateExpression: "SET lastMessage = :msg, lastMessageAt = :ts, #ttl = :ttl",
      ExpressionAttributeNames: { "#ttl": "ttl" },
      ExpressionAttributeValues: { ":msg": preview, ":ts": now, ":ttl": getTTL() },
    })),
    docClient.send(new UpdateCommand({
      TableName: TABLE,
      Key: { PK: `USER#${recipientId}`, SK: `CONV#${conversationId}` },
      UpdateExpression: "SET lastMessage = :msg, lastMessageAt = :ts, #ttl = :ttl, unreadUser = unreadUser + :one",
      ExpressionAttributeNames: { "#ttl": "ttl" },
      ExpressionAttributeValues: { ":msg": preview, ":ts": now, ":ttl": getTTL(), ":one": 1 },
    })),
  ]);
};

/** Reset unread count on a specific user's own DIRECT conversation record. */
const resetDirectUnread = async (userId, conversationId) => {
  await docClient.send(new UpdateCommand({
    TableName: TABLE,
    Key: { PK: `USER#${userId}`, SK: `CONV#${conversationId}` },
    UpdateExpression: "SET unreadUser = :zero",
    ExpressionAttributeValues: { ":zero": 0 },
  }));
};

/** Update friendshipStatus on both participants' records. */
const updateFriendshipStatus = async (conversationId, userId1, userId2, status) => {
  await Promise.all([
    docClient.send(new UpdateCommand({
      TableName: TABLE,
      Key: { PK: `USER#${userId1}`, SK: `CONV#${conversationId}` },
      UpdateExpression: "SET friendshipStatus = :s",
      ExpressionAttributeValues: { ":s": status },
    })),
    docClient.send(new UpdateCommand({
      TableName: TABLE,
      Key: { PK: `USER#${userId2}`, SK: `CONV#${conversationId}` },
      UpdateExpression: "SET friendshipStatus = :s",
      ExpressionAttributeValues: { ":s": status },
    })),
  ]);
};

const deleteConversation = async (conversationId, userId) => {
  const conv = await scanConversationById(conversationId);
  if (!conv) return;
  const { UpdateCommand } = require('@aws-sdk/lib-dynamodb');
  
  const currentDeletedBy = conv.deletedBy || [];
  if (!currentDeletedBy.includes(userId)) {
    currentDeletedBy.push(userId);
  }

  const clearedAtField = `clearedAt_${userId.replace(/[^a-zA-Z0-9_]/g, '')}`;

  await docClient.send(new UpdateCommand({
    TableName: TABLE,
    Key: { PK: conv.PK, SK: conv.SK },
    UpdateExpression: 'SET deletedBy = :db, #clearedAt = :ts',
    ExpressionAttributeNames: { '#clearedAt': clearedAtField },
    ExpressionAttributeValues: { ':db': currentDeletedBy, ':ts': Date.now() }
  }));
};

module.exports = {
  createConversation,
  findExistingConversation,
  getConversationsByUser,
  getConversationsBySeller,
  getConversationById: scanConversationById,
  updateLastMessage,
  resetUnread,
  deleteConversation,
  // DIRECT conversation helpers
  getUserConversationRecord,
  createDirectConversation,
  findExistingDirectConversation,
  updateDirectLastMessage,
  resetDirectUnread,
  updateFriendshipStatus,
};
