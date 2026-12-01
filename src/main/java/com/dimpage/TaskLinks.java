package com.dimpage;

import java.time.Instant;
import java.util.*;

final class TaskLinks {
    private TaskLinks() {}
    @SuppressWarnings("unchecked")
    static List<Map<String,Object>> tasks(Map<String,Object> meta) {
        return (List<Map<String,Object>>)meta.computeIfAbsent("tasks",k->new ArrayList<>());
    }
    @SuppressWarnings("unchecked")
    static Map<String,Map<String,Object>> items(Object content) {
        var result=new LinkedHashMap<String,Map<String,Object>>();
        if(content==null)return result;
        var queue=new ArrayDeque<Object>();queue.add(content);
        while(!queue.isEmpty()) {
            Object raw=queue.remove();if(!(raw instanceof Map<?,?>))continue;
            var node=(Map<String,Object>)raw;
            if("taskItem".equals(node.get("type")) && node.get("attrs") instanceof Map<?,?> attrs && attrs.get("itemId") instanceof String id) {
                if(result.put(id,node)!=null)PageContent.bad();
            }
            if(node.get("content") instanceof List<?> children)for(int i=children.size()-1;i>=0;i--)queue.addFirst(children.get(i));
        }
        return result;
    }
    static String title(Map<String,Object> item) {
        var text=new StringBuilder();
        if(item.get("content") instanceof List<?> blocks && !blocks.isEmpty()) {
            var queue=new ArrayDeque<Object>();queue.add(blocks.getFirst());
            while(!queue.isEmpty())if(queue.remove() instanceof Map<?,?> node) {
                if(node.get("text") instanceof String s)text.append(s);
                if(node.get("content") instanceof List<?> children)for(int i=children.size()-1;i>=0;i--)queue.addFirst(children.get(i));
            }
        }
        String value=text.toString().strip();return value.isEmpty()?"체크리스트 업무":value.substring(0,Math.min(200,value.length()));
    }
    static boolean checked(Map<String,Object> item) {return item.get("attrs") instanceof Map<?,?> attrs && Boolean.TRUE.equals(attrs.get("checked"));}
    @SuppressWarnings("unchecked")
    static void check(Map<String,Object> item,boolean checked) {((Map<String,Object>)item.get("attrs")).put("checked",checked);}
    static void cancelNotifications(Map<String,Object> meta,String task) {
        if(meta.get("notifications") instanceof List<?> values)meta.put("notifications",values.stream().filter(n->!(n instanceof Map<?,?> notification && task.equals(notification.get("task")) && "task-reminder".equals(notification.get("kind")) && !Boolean.TRUE.equals(notification.get("read")))).toList());
    }
    static void completed(Map<String,Object> task,String status) {
        if("완료".equals(status)) {
            if(!"완료".equals(task.get("status")))task.put("completedAt",Instant.now().toString());
        } else task.put("completedAt",null);
        task.put("status",status);
    }
    static boolean synchronize(Map<String,Object> meta,String page,Object content) {
        if(!Integer.valueOf(2).equals(meta.get("taskProtocol")))return false;
        var items=items(content);boolean changed=false;
        for(var task:tasks(meta))if(page.equals(task.get("page")) && task.get("sourceItem") instanceof String id) {
            var item=items.get(id);var before=new LinkedHashMap<>(task);
            if(item==null)task.put("sourceItem",null);
            else {
                task.put("title",title(item));
                if(checked(item))completed(task,"완료");
                else if("완료".equals(task.get("status")))completed(task,"예정");
            }
            if(!before.equals(task)) {
                task.put("revision",((Number)task.get("revision")).longValue()+1);
                task.put("updatedAt",Instant.now().toString());changed=true;
                if(Set.of("완료","보류").contains(task.get("status")))cancelNotifications(meta,task.get("id").toString());
            }
        }
        return changed;
    }
}
