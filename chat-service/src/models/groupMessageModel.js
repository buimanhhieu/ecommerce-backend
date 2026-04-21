const { PutCommand, UpdateCommand, QueryCommand } = require('@aws-sdk/lib-dynamodb');
const { docClient } = require('../config/dynamodb');
const { v4: uuidv4 } = require('uuid');

const TABLE = process.env.DYNAMODB_TABLE_GROUP_MESSAGES || 'chat_group_messages';
const NUM_SHARDS = 10;
const TTL_DAYS = 30;

const getTTL = () => Math.floor(Date.now() / 1000) + TTL_DAYS * 24 * 60 * 60;

/**
 * Create a message in a random shard to avoid hot partition.
 * PK = GROUP#groupId#SHARD#N  (N = timestamp % 10)
 * SK = MSG#timestamp#messageId
 */
const createGroupMessage = async ({ groupId, senderId, senderRole = 'USER', type = 'TEXT', content, replyTo = null, mentions = [], important = false }) => {
  const messageId = uuidv4();
  const now = new Date().toISOString();
  const shard = Date.now() % NUM_SHARDS;

  const item = {
    PK: `GROUP#${groupId}#SHARD#${shard}`,
    SK: `MSG#${now}#${messageId}`,
    messageId,
    groupId,
    senderId,
    senderRole,
    type,
    content,
    recalled: false,
    deletedBy: [],
    reactions: {},
    replyTo: replyTo || null,
    mentions: mentions || [],
    isPinned: false,
    important: !!important,
    createdAt: now,
    ttl: getTTL(),
  };

  await docClient.send(new PutCommand({ TableName: TABLE, Item: item }));
  return item;
};

/**
 * Query all 10 shards in parallel, merge, sort DESC, apply filters, paginate.
 */
const getGroupMessages = async (groupId, userId, limit = 30, _lastKey = null, clearedAt = 0) => {
  const shardQueries = Array.from({ length: NUM_SHARDS }, (_, i) =>
    docClient.send(
      new QueryCommand({
        TableName: TABLE,
        KeyConditionExpression: 'PK = :pk AND begins_with(SK, :prefix)',
        ExpressionAttributeValues: {
          ':pk': `GROUP#${groupId}#SHARD#${i}`,
          ':prefix': 'MSG#',
        },
        ScanIndexForward: false,
        // Fetch more per shard so that after merge we have enough
        Limit: limit * 2,
      })
    )
  );

  const results = await Promise.all(shardQueries);
  const allItems = results.flatMap((r) => r.Items || []);

  // Sort DESC by SK (MSG#timestamp#id)
  allItems.sort((a, b) => b.SK.localeCompare(a.SK));

  // Filter
  const filtered = allItems.filter((item) => {
    if (item.recalled) return true; // still show recalled bubble
    if (item.deletedBy && item.deletedBy.includes(userId)) return false;
    if (clearedAt > 0 && item.createdAt) {
      const t = new Date(item.createdAt).getTime();
      if (!isNaN(t) && t < clearedAt) return false;
    }
    return true;
  });

  // Apply limit and reverse to chronological order for display
  const page = filtered.slice(0, limit).reverse();

  return { messages: page, nextKey: null };
};

/**
 * Find a single message by messageId — query all shards, filter by messageId.
 */
const getGroupMessageById = async (groupId, messageId) => {
  const shardQueries = Array.from({ length: NUM_SHARDS }, (_, i) =>
    docClient.send(
      new QueryCommand({
        TableName: TABLE,
        KeyConditionExpression: 'PK = :pk AND begins_with(SK, :prefix)',
        FilterExpression: 'messageId = :mid',
        ExpressionAttributeValues: {
          ':pk': `GROUP#${groupId}#SHARD#${i}`,
          ':prefix': 'MSG#',
          ':mid': messageId,
        },
      })
    )
  );

  const results = await Promise.all(shardQueries);
  for (const r of results) {
    if (r.Items && r.Items.length > 0) return r.Items[0];
  }
  return null;
};

const recallGroupMessage = async (groupId, messageId) => {
  const msg = await getGroupMessageById(groupId, messageId);
  if (!msg) return null;

  await docClient.send(
    new UpdateCommand({
      TableName: TABLE,
      Key: { PK: msg.PK, SK: msg.SK },
      UpdateExpression: 'SET recalled = :t, content = :c',
      ExpressionAttributeValues: { ':t': true, ':c': '' },
    })
  );
  return { ...msg, recalled: true, content: '' };
};

const softDeleteGroupMessage = async (groupId, messageId, userId) => {
  const msg = await getGroupMessageById(groupId, messageId);
  if (!msg) return null;

  const current = msg.deletedBy || [];
  if (!current.includes(userId)) current.push(userId);

  await docClient.send(
    new UpdateCommand({
      TableName: TABLE,
      Key: { PK: msg.PK, SK: msg.SK },
      UpdateExpression: 'SET deletedBy = :db',
      ExpressionAttributeValues: { ':db': current },
    })
  );
  return { messageId, deletedBy: current };
};

const addGroupReaction = async (groupId, messageId, emoji, userId) => {
  const msg = await getGroupMessageById(groupId, messageId);
  if (!msg) return null;

  const existing = (msg.reactions || {})[emoji] || [];
  const alreadyReacted = existing.includes(userId);
  let updatedList = alreadyReacted
    ? existing.filter((id) => id !== userId)
    : [...existing, userId];

  const newReactions = { ...(msg.reactions || {}), [emoji]: updatedList };
  if (newReactions[emoji].length === 0) delete newReactions[emoji];

  await docClient.send(
    new UpdateCommand({
      TableName: TABLE,
      Key: { PK: msg.PK, SK: msg.SK },
      UpdateExpression: 'SET reactions = :r',
      ExpressionAttributeValues: { ':r': newReactions },
    })
  );
  return { messageId, reactions: newReactions };
};

const setPinned = async (groupId, messageId, isPinned) => {
  const msg = await getGroupMessageById(groupId, messageId);
  if (!msg) return null;

  await docClient.send(
    new UpdateCommand({
      TableName: TABLE,
      Key: { PK: msg.PK, SK: msg.SK },
      UpdateExpression: 'SET isPinned = :p',
      ExpressionAttributeValues: { ':p': isPinned },
    })
  );
  return { messageId, isPinned };
};

const updateGroupMessageContent = async (groupId, messageId, content) => {
  const msg = await getGroupMessageById(groupId, messageId);
  if (!msg) return null;
  await docClient.send(
    new UpdateCommand({
      TableName: TABLE,
      Key: { PK: msg.PK, SK: msg.SK },
      UpdateExpression: 'SET content = :c',
      ExpressionAttributeValues: { ':c': content },
    })
  );
  return { ...msg, content };
};

module.exports = {
  createGroupMessage,
  getGroupMessages,
  getGroupMessageById,
  updateGroupMessageContent,
  recallGroupMessage,
  softDeleteGroupMessage,
  addGroupReaction,
  setPinned,
};
