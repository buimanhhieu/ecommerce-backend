const express = require('express');
const router = express.Router();
const authMiddleware = require('../middleware/authMiddleware');
const chatController = require('../controllers/chatController');
const uploadController = require('../controllers/uploadController');
const friendController = require('../controllers/friendController');

router.use(authMiddleware);

router.post('/conversations', chatController.createConversation);
router.get('/conversations', chatController.getConversations);
router.get('/conversations/:id', chatController.getConversationDetail);
router.get('/conversations/:id/messages', chatController.getMessages);
router.post('/conversations/:id/messages', chatController.sendMessage);
router.put('/conversations/:id/read', chatController.markAsRead);
router.put('/conversations/:id/messages/:msgId/recall', chatController.recallMessage);
router.delete('/conversations/:id', chatController.deleteConversation);
router.delete('/conversations/:id/messages/:msgId', chatController.deleteMessage);
router.post('/conversations/:id/messages/:msgId/reactions', chatController.addReaction);
router.post('/upload', uploadController.upload.single('file'), uploadController.uploadFile);

// Friend / contact routes
router.get('/users/search', friendController.searchUser);
router.post('/friends/request', friendController.sendFriendRequest);
router.post('/friends/accept', friendController.acceptFriendRequest);
router.get('/friends', friendController.getFriends);

module.exports = router;
