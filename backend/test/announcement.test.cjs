const {test} = require('node:test');
const assert = require('node:assert/strict');
const {NotificationsService} = require('../dist/notifications/notifications.service');

test('only explicit informational messages without a panel use data-only FCM', async () => {
  const service = new NotificationsService();
  const calls = [];
  service.messaging = {sendEachForMulticast: async msg => {
    calls.push(msg);
    return {successCount:1, failureCount:0, responses:[{success:true}]};
  }};
  for (const data of [{type:'info',title:'ignored'}, {type:'info', panelId:'p'}, {type:'comment',panelId:'p'}, {}]) {
    await service.sendToTokens(['test'], 'Title', 'Message', data);
  }
  assert.deepEqual(calls[0].data,{type:'info',title:'Title',body:'Message'});
  assert.equal(calls[0].notification, undefined);
  assert.equal(calls[0].android.notification, undefined);
  for (const msg of calls.slice(1)) {
    assert.deepEqual(msg.notification,{title:'Title',body:'Message'});
    assert.equal(msg.android.notification.channelId,'plotrelay_updates');
  }
  assert.equal(calls[2].data.panelId,'p');
});
