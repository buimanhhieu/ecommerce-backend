const pollModel = require('../models/pollModel');
const pollVoteModel = require('../models/pollVoteModel');
const groupMessageModel = require('../models/groupMessageModel');
const { requireMember } = require('./groupService');
const { getIO } = require('../config/socket');

const safeEmit = (fn) => {
  try { fn(); } catch (_) {}
};

const createPoll = async (groupId, senderId, question, options, isMultiple) => {
  await requireMember(groupId, senderId);

  // First create a placeholder message to get a messageId
  const message = await groupMessageModel.createGroupMessage({
    groupId,
    senderId,
    type: 'POLL',
    content: '', // will be updated with pollId after creation
  });

  const poll = await pollModel.createPoll(groupId, message.messageId, question, options, isMultiple, senderId);

  // Update message content to reference pollId
  // (poll data is embedded in the new_group_message event for clients)
  safeEmit(() => {
    const io = getIO();
    io.to(`group:${groupId}`).emit('new_group_message', {
      groupId,
      message: { ...message, content: poll.pollId },
      poll,
    });
  });

  return { message, poll };
};

const vote = async (groupId, pollId, optionIds, userId) => {
  await requireMember(groupId, userId);

  const poll = await pollModel.getPoll(groupId, pollId);
  if (!poll) throw Object.assign(new Error('Bình chọn không tồn tại'), { status: 404 });
  if (poll.closedAt) throw Object.assign(new Error('Bình chọn đã kết thúc'), { status: 400 });

  // Validate optionIds
  const validIds = poll.options.map((o) => o.optionId);
  const invalid = optionIds.filter((id) => !validIds.includes(id));
  if (invalid.length > 0) throw Object.assign(new Error('Option không hợp lệ'), { status: 400 });

  // Enforce single-choice rule
  if (!poll.isMultiple && optionIds.length > 1) {
    throw Object.assign(new Error('Bình chọn này chỉ cho phép chọn 1 đáp án'), { status: 400 });
  }

  await pollVoteModel.vote(groupId, pollId, userId, optionIds);

  // Fetch updated poll for broadcast (only voteCount, not voter list)
  const updated = await pollModel.getPoll(groupId, pollId);

  safeEmit(() => {
    const io = getIO();
    io.to(`group:${groupId}`).emit('poll_updated', {
      groupId,
      pollId,
      options: updated.options,
      closed: !!updated.closedAt,
    });
  });

  // Re-emit the poll message with bumped timestamp so it moves to bottom (Zalo behavior)
  const pollMessage = await groupMessageModel.getGroupMessageById(groupId, updated.messageId);
  if (pollMessage) {
    safeEmit(() => {
      const io = getIO();
      io.to(`group:${groupId}`).emit('new_group_message', {
        groupId,
        message: { ...pollMessage, createdAt: new Date().toISOString() },
        poll: updated,
      });
    });
  }

  return updated;
};

const unvote = async (groupId, pollId, userId) => {
  await requireMember(groupId, userId);

  const poll = await pollModel.getPoll(groupId, pollId);
  if (!poll) throw Object.assign(new Error('Bình chọn không tồn tại'), { status: 404 });
  if (poll.closedAt) throw Object.assign(new Error('Bình chọn đã kết thúc'), { status: 400 });

  await pollVoteModel.unvote(groupId, pollId, userId);

  const updated = await pollModel.getPoll(groupId, pollId);

  safeEmit(() => {
    const io = getIO();
    io.to(`group:${groupId}`).emit('poll_updated', {
      groupId,
      pollId,
      options: updated.options,
      closed: false,
    });
  });

  // Re-emit the poll message with bumped timestamp so it moves to bottom (Zalo behavior)
  const pollMessage = await groupMessageModel.getGroupMessageById(groupId, updated.messageId);
  if (pollMessage) {
    safeEmit(() => {
      const io = getIO();
      io.to(`group:${groupId}`).emit('new_group_message', {
        groupId,
        message: { ...pollMessage, createdAt: new Date().toISOString() },
        poll: updated,
      });
    });
  }

  return updated;
};

const closePoll = async (groupId, pollId, requesterId) => {
  await requireMember(groupId, requesterId);

  const poll = await pollModel.getPoll(groupId, pollId);
  if (!poll) throw Object.assign(new Error('Bình chọn không tồn tại'), { status: 404 });
  if (poll.closedAt) throw Object.assign(new Error('Bình chọn đã kết thúc'), { status: 400 });

  // Only creator or OWNER/DEPUTY can close
  const member = await (require('./groupService')).requireMember(groupId, requesterId);
  if (poll.createdBy !== requesterId && member.role === 'MEMBER') {
    throw Object.assign(new Error('Không có quyền kết thúc bình chọn này'), { status: 403 });
  }

  await pollModel.closePoll(groupId, pollId);

  safeEmit(() => {
    const io = getIO();
    io.to(`group:${groupId}`).emit('poll_updated', {
      groupId,
      pollId,
      options: poll.options,
      closed: true,
    });
  });
};

const getPoll = async (groupId, pollId, requesterId) => {
  await requireMember(groupId, requesterId);
  const poll = await pollModel.getPoll(groupId, pollId);
  if (!poll) throw Object.assign(new Error('Bình chọn không tồn tại'), { status: 404 });

  // Attach user's own vote
  const myVote = await pollVoteModel.getVote(pollId, requesterId);
  return { ...poll, myVote: myVote ? myVote.optionIds : [] };
};

const listPolls = async (groupId, requesterId) => {
  await requireMember(groupId, requesterId);
  return pollModel.listPolls(groupId);
};

module.exports = {
  createPoll,
  vote,
  unvote,
  closePoll,
  getPoll,
  listPolls,
};
