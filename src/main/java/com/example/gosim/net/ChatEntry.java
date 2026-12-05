package com.example.gosim.net;

/**
 * 一条聊天记录：发送者会话 ID、座位、昵称与正文。
 * <p>会话 ID 才是「谁说的」的权威标识——座位会被后来的人复用，
 * 只靠座位判断「这条是不是我说的」，重连后就会把自己的话按颜色标错。</p>
 * <p>服务端缓存最近若干条，中途加入的客人握手时一次性收到，能接上前面的对话。</p>
 */
public record ChatEntry(String session, int seat, String name, String text) {
}
