const { kafka } = require('../config/kafka');

/**
 * Kafka consumer cho topic `order_update` từ order-service.
 * Payload: { orderId, userId, status }
 * Phát Socket.IO event `order_status_updated` cho client để invalidate cache
 * và render lại INVOICE/ORDER card với status mới.
 *
 * Broadcast tới tất cả socket — payload chỉ {orderId, status} nhẹ, client tự lọc
 * (chỉ component đang render card đúng orderId mới re-fetch). Đỡ phải lookup
 * sellerIds từ order-service.
 */
const registerOrderEventsConsumer = async (io) => {
  const consumer = kafka.consumer({ groupId: 'chat-service-order-events' });
  try {
    await consumer.connect();
    await consumer.subscribe({ topic: 'order_update', fromBeginning: false });

    await consumer.run({
      eachMessage: async ({ message }) => {
        try {
          const raw = message.value?.toString();
          if (!raw) return;
          const event = JSON.parse(raw);
          const { orderId, userId, status } = event;
          if (!orderId || !status) return;

          io.emit('order_status_updated', { orderId, status, userId });
          console.log(`[KAFKA] order_status_updated relayed: orderId=${orderId} status=${status}`);
        } catch (err) {
          console.error('[KAFKA] order_update parse error:', err.message);
        }
      },
    });

    console.log('[KAFKA] order_update consumer started');
  } catch (err) {
    console.error('[KAFKA] order_update consumer failed to start:', err.message);
  }
};

module.exports = { registerOrderEventsConsumer };
