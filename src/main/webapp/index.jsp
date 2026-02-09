<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<script src="https://cdn.bootcdn.net/ajax/libs/dayjs/1.4.1/dayjs.min.js"></script>

<title>聊天室</title>
</head>
<body>
<div style="text-align: center;background-color: '#ffffff';margin:0 auto;border:1px solid #000;width:600px;height:650px">
    <br>欢迎来到聊天室：<br/><br/>
    <textarea id="content" cols="60" rows="30" readonly="readonly"></textarea><br>
    <input type="text" id="sendMsg">
    <button type="button" onclick="sendMsg()">发送消息</button>
    <br/><br/>
    用户：<input type="text" id="user">
    <button onclick="joinRoom()">加入群聊</button>
    <button onclick="exitRoom()">退出群聊</button>
</div>
</body>
</html>

<script type="text/javascript">
var url = "ws://127.0.0.1:8080/Test/websocket/";
var ws = null;
//加入聊天室
function joinRoom() {
    if (ws) {
        alert("你已经在聊天室，不能再加入");
        return;
    }
    var user = document.getElementById("user").value;
    ws = new WebSocket(url + user);
    //与服务端建立连接触发
    ws.onopen = function () {
      console.log("与服务器成功建立连接");
      alert("加入成功！");
    };
    //服务端推送消息触发
    ws.onmessage = function (ev) {
        talking(ev.data);
    };

    //发生错误触发
    ws.onerror = function () {
        console.log("连接错误")
    };
    //正常关闭触发
    ws.onclose = function () {
        console.log("连接关闭");
    };
}

//退出聊天室
function exitRoom() {
    closeWebSocket();
    alert("退出成功！");
}

function sendMsg() {
    if(!ws){
        alert("你已掉线，请重新加入");
        return;
    }
    //消息发送
    ws.send(document.getElementById("sendMsg").value);
    document.getElementById("sendMsg").value = "";


}

function closeWebSocket() {
    if(ws){
        ws.close();
        ws = null;
    }
}

function talking(content) {
    document.getElementById("content").append(content + "	"+dayjs().format('YYYY-MM-DD HH:mm:ss')+"\r\n");
}
</script>
        
