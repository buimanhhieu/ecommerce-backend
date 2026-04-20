const chatService = require('../services/chatService');
const messageModel = require('../models/messageModel');
const conversationModel = require('../models/conversationModel');

// Track active calls: callId → { conversationId, callType, callerId, callerRole, startedAt }
const activeCalls = new Map();

const registerChatHandlers = (io) => {
  io.on('connection', (socket) => {
    console.log(`User connected: ${socket.userId} (${socket.userRole})`);

    // Join personal notification room so user receives notifications from any conversation
    socket.join(`user:${socket.userId}`);

    socket.on('join_conversation', ({ conversationId }) => {
      socket.join(conversationId);
      console.log(`${socket.userId} joined room ${conversationId}`);
    });

    socket.on('send_message', async ({ conversationId, type, content }) => {
      try {
        const { message, conversation } = await chatService.sendMessage({
          conversationId,
          senderId: socket.userId,
          senderRole: socket.userRole,
          type: type || 'TEXT',
          content,
        });

        // Broadcast message to all clients in the conversation room
        io.to(conversationId).emit('new_message', { message });

        const recipientId =
          socket.userId === conversation.userId ? conversation.sellerId : conversation.userId;

        io.to(`user:${recipientId}`).emit('new_notification', {
          conversationId,
          fromUserId: socket.userId,
          fromRole: socket.userRole,
          preview: typeof content === 'string' ? content.substring(0, 50) : '',
          type: type || 'TEXT',
          timestamp: message.createdAt,
        });
      } catch (err) {
        socket.emit('error', { message: err.message });
      }
    });

    socket.on('typing', ({ conversationId }) => {
      socket.to(conversationId).emit('user_typing', {
        senderId: socket.userId,
        senderRole: socket.userRole,
      });
    });

    socket.on('mark_read', async ({ conversationId }) => {
      try {
        await chatService.markAsRead(conversationId, socket.userId, socket.userRole);
        socket.to(conversationId).emit('message_read', {
          conversationId,
          userId: socket.userId,
        });
      } catch (err) {
        socket.emit('error', { message: err.message });
      }
    });

    socket.on('recall_message', async ({ conversationId, messageId }) => {
      try {
        const result = await chatService.recallMessage(conversationId, messageId, socket.userId);
        if (result) {
          io.to(conversationId).emit('message_recalled', { conversationId, messageId });
        }
      } catch (err) {
        socket.emit('error', { message: err.message });
      }
    });

    socket.on('add_reaction', async ({ conversationId, messageId, emoji }) => {
      try {
        const result = await chatService.addReaction(conversationId, messageId, emoji, socket.userId);
        if (result) {
          io.to(conversationId).emit('reaction_updated', {
            conversationId,
            messageId,
            reactions: result.reactions,
          });
        }
      } catch (err) {
        socket.emit('error', { message: err.message });
      }
    });

    // ── Video Call Signaling ─────────────────────────────────────────────────

    socket.on('call_initiate', async ({ conversationId, callId, callType, callerName, offer }) => {
      try {
        // Store active call metadata for duration tracking
        activeCalls.set(callId, {
          conversationId,
          callType: callType || 'video',
          callerId: socket.userId,
          callerRole: socket.userRole,
          callerName: callerName || socket.userId,
          startedAt: null, // set when answered
        });

        // Build payload — MUST include offer so callee can answer
        const payload = {
          conversationId,
          callId,
          callType: callType || 'video',
          callerId: socket.userId,
          callerRole: socket.userRole,
          callerName: callerName || socket.userId,
          offer, // ← SDP offer for WebRTC negotiation
        };

        // 1. Emit to conversation room (for users already on /chat)
        socket.to(conversationId).emit('incoming_call', payload);

        // 2. Also emit to recipient's personal room (for users NOT on /chat page)
        //    Look up conversation to find recipient userId
        const conversation = await conversationModel.getConversationById(conversationId);
        if (conversation) {
          const recipientId = socket.userId === conversation.userId
            ? conversation.sellerId
            : conversation.userId;
          if (recipientId) {
            io.to(`user:${recipientId}`).emit('incoming_call', payload);
          }
        }

        console.log(`[CALL] ${socket.userId} initiated call ${callId} (${callType}) in ${conversationId}`);
      } catch (err) {
        console.error('[CALL] call_initiate error:', err.message);
      }
    });

    socket.on('call_answer', ({ conversationId, callId, answer }) => {
      // Mark call as started (for duration tracking)
      if (activeCalls.has(callId)) {
        activeCalls.get(callId).startedAt = Date.now();
      }

      socket.to(conversationId).emit('call_answered', {
        conversationId,
        callId,
        answer,
        answererId: socket.userId,
      });
      console.log(`[CALL] ${socket.userId} answered call ${callId}`);
    });

    socket.on('call_reject', async ({ conversationId, callId }) => {
      try {
        const meta = activeCalls.get(callId);
        activeCalls.delete(callId);

        // Notify the caller
        socket.to(conversationId).emit('call_rejected', {
          conversationId,
          callId,
          rejecterId: socket.userId,
        });

        // Save "missed call" message so both parties see it in history
        const callType = meta?.callType || 'video';
        const callContent = JSON.stringify({
          callId,
          callType,
          status: 'missed', // caller side sees it as missed
          duration: 0,
        });

        // Save as the caller's message (system perspective: caller initiated)
        const senderId = meta?.callerId || socket.userId;
        const senderRole = meta?.callerRole || socket.userRole;

        const { message } = await chatService.sendMessage({
          conversationId,
          senderId,
          senderRole,
          type: 'CALL',
          content: callContent,
        });

        io.to(conversationId).emit('new_message', { message });
        console.log(`[CALL] ${socket.userId} rejected call ${callId}`);
      } catch (err) {
        console.error('[CALL] call_reject error:', err.message);
      }
    });

    socket.on('call_end', async ({ conversationId, callId, duration }) => {
      try {
        const meta = activeCalls.get(callId);
        activeCalls.delete(callId);

        socket.to(conversationId).emit('call_ended', {
          conversationId,
          callId,
          endedById: socket.userId,
        });

        // Calculate actual duration
        let callDuration = duration || 0;
        if (meta?.startedAt && !duration) {
          callDuration = Math.floor((Date.now() - meta.startedAt) / 1000);
        }

        const callType = meta?.callType || 'video';
        const status = callDuration > 0 ? 'ended' : 'missed';

        const callContent = JSON.stringify({
          callId,
          callType,
          status,
          duration: callDuration,
        });

        const senderId = meta?.callerId || socket.userId;
        const senderRole = meta?.callerRole || socket.userRole;

        const { message } = await chatService.sendMessage({
          conversationId,
          senderId,
          senderRole,
          type: 'CALL',
          content: callContent,
        });

        io.to(conversationId).emit('new_message', { message });
        console.log(`[CALL] call ${callId} ended, duration=${callDuration}s`);
      } catch (err) {
        console.error('[CALL] call_end error:', err.message);
      }
    });

    // WebRTC signaling: relay SDP offer/answer and ICE candidates
    socket.on('webrtc_signal', ({ conversationId, callId, signal }) => {
      socket.to(conversationId).emit('webrtc_signal', {
        conversationId,
        callId,
        signal,
        fromUserId: socket.userId,
      });
    });

    // ── Group chat socket events ─────────────────────────────────────────────

    socket.on('join_group', ({ groupId }) => {
      socket.join(`group:${groupId}`);
      console.log(`${socket.userId} joined group room group:${groupId}`);
    });

    socket.on('leave_group', ({ groupId }) => {
      socket.leave(`group:${groupId}`);
    });

    socket.on('group_typing', ({ groupId }) => {
      socket.to(`group:${groupId}`).emit('group_typing', {
        groupId,
        userId: socket.userId,
      });
    });

    socket.on('disconnect', () => {
      console.log(`User disconnected: ${socket.userId}`);
    });
  });
};

module.exports = { registerChatHandlers };
