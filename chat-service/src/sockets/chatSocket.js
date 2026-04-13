const chatService = require('../services/chatService');
const messageModel = require('../models/messageModel');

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

        // Send real-time notification to recipient's personal room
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

    socket.on('disconnect', () => {
      console.log(`User disconnected: ${socket.userId}`);
    });
  });
};

module.exports = { registerChatHandlers };
