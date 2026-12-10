/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package com.celements.blog.plugin;

import static org.easymock.EasyMock.*;
import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.Before;
import org.junit.Test;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.query.Query;
import org.xwiki.query.QueryManager;

import com.celements.blog.service.IBlogServiceRole;
import com.celements.common.test.AbstractComponentTest;
import com.xpn.xwiki.XWiki;
import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.objects.BaseObject;
import com.xpn.xwiki.web.XWikiMessageTool;
import com.xpn.xwiki.web.XWikiRequest;

public class BlogPluginTest extends AbstractComponentTest {

  BlogPlugin plugin;
  private IBlogServiceRole blogServiceMock;

  @Before
  public void setUp_BlogPluginTest() throws Exception {
    registerComponentMock(QueryManager.class);
    plugin = new BlogPlugin("", "", getXContext());
    blogServiceMock = createDefaultMock(IBlogServiceRole.class);
    plugin.injected_BlogService = blogServiceMock;
  }

  @Test
  public void testSubscribeNewsletter_trimsEmailBeforeLookupAndSave() throws Exception {
    String receiverDocName = "NewsletterReceivers.abc";
    XWikiDocument blogDoc = new XWikiDocument(new DocumentReference(getXContext().getDatabase(),
        "My", "Newsletter"));
    XWikiDocument receiverDoc = createDefaultMock(XWikiDocument.class);
    XWikiContext context = mockContext(null, blogDoc);
    XWikiRequest request = createDefaultMock(XWikiRequest.class);
    expect(context.getRequest()).andReturn(request);
    expect(request.getParameterMap()).andReturn(Collections.singletonMap("emailadresse",
        new String[] { " \tMyName+Tag@email.com \t" }));
    mockQuery("myname+tag@email.com", Collections.singletonList(receiverDocName));
    expect(getMock(XWiki.class).exists(receiverDocName, context)).andReturn(true);
    expect(getMock(XWiki.class).getDocument(receiverDocName, context)).andReturn(receiverDoc);
    expect(receiverDoc.getObject("Celements.NewsletterReceiverClass", "subscribed",
        blogDoc.getFullName(), false)).andReturn(null);
    BaseObject subscription = new BaseObject();
    expect(receiverDoc.newObject("Celements.NewsletterReceiverClass", context))
        .andReturn(subscription);
    getMock(XWiki.class).saveDocument(receiverDoc, context);

    replayDefault();
    assertEquals(receiverDocName, plugin.subscribeNewsletter(false, context));
    assertEquals("myname+tag@email.com", subscription.getStringValue("email"));
    verifyDefault();
  }

  @Test
  public void testSubscribeNewsletter_rejectsMalformedEmailBeforeLookup() throws Exception {
    XWikiContext context = createDefaultMock(XWikiContext.class);
    XWikiRequest request = createDefaultMock(XWikiRequest.class);
    expect(context.getRequest()).andReturn(request);
    expect(request.getParameterMap()).andReturn(Collections.singletonMap("emailadresse",
        new String[] { " user@example.com. " }));

    replayDefault();
    assertEquals("", plugin.subscribeNewsletter(false, context));
    verifyDefault();
  }

  @Test
  public void testUnsubscribeNewsletter_trimsEmailBeforeRestoringPlus() throws Exception {
    assertUnsubscribes(" XYZ@test.com", "xyz@test.com");
  }

  @Test
  public void testUnsubscribeNewsletter_preservesEncodedPlusTag() throws Exception {
    assertUnsubscribes("User+Tag@example.com", "user+tag@example.com");
  }

  @Test
  public void testUnsubscribeNewsletter_restoresLegacyPlusTag() throws Exception {
    assertUnsubscribes(" User Tag@example.com ", "user+tag@example.com");
  }

  @Test
  public void testUnsubscribeNewsletter_rejectsMalformedEmailBeforeLookupAndSave() throws Exception {
    XWikiContext context = createDefaultMock(XWikiContext.class);
    XWikiRequest request = createDefaultMock(XWikiRequest.class);
    expect(context.getRequest()).andReturn(request);
    expect(request.get("emailadresse")).andReturn(" user+tag@example.com. ");

    replayDefault();
    assertFalse(plugin.unsubscribeNewsletter(context));
    verifyDefault();
  }

  private void assertUnsubscribes(String emailParam, String email) throws Exception {
    XWikiDocument blogDoc = createDefaultMock(XWikiDocument.class);
    XWikiContext context = mockContext(null, blogDoc);
    XWikiRequest request = createDefaultMock(XWikiRequest.class);
    expect(context.getRequest()).andReturn(request);
    expect(request.get("emailadresse")).andReturn(emailParam);
    mockQuery(email, Collections.emptyList());
    expect(blogDoc.getObject("Celements2.BlogConfigClass")).andReturn(null);
    expect(blogDoc.getObject("XWiki.ArticleClass")).andReturn(null);
    expect(blogDoc.getFullName()).andReturn("My.Newsletter");
    BaseObject subscription = new BaseObject();
    subscription.setIntValue("is_active", 1);
    expect(blogDoc.getObject("Celements2.ReceiverEMail", "email", email, false))
        .andReturn(subscription);
    getMock(XWiki.class).saveDocument(blogDoc, context);

    replayDefault();
    assertTrue(plugin.unsubscribeNewsletter(context));
    assertEquals(0, subscription.getIntValue("is_active"));
    verifyDefault();
  }

  @Test
  public void testBatchImportReceivers_Exception() throws Exception {
    Map<String, String> result = new TreeMap<>();
    result.put("myname@email.com", "invalid");
    String importData = "\r\n,My Name <myName@email.com>,,,,";
    String nl = "My.Newsletter";
    XWikiMessageTool messageTool = createDefaultMock(XWikiMessageTool.class);
    expect(messageTool.get(eq("cel_newsletter_subscriber_invalid"))).andReturn("invalid").once();
    XWikiContext context = mockContext(messageTool, null);
    expect(getMock(XWiki.class).generateRandomString(eq(16))).andReturn("abc");
    expect(getMock(XWiki.class).exists(eq("NewsletterReceivers.abc"), same(context)))
        .andReturn(false);
    expect(getMock(XWiki.class).getDocument(eq("NewsletterReceivers.abc"), same(context))).andThrow(
        new XWikiException());
    mockQuery("myname@email.com", Collections.emptyList());
    replayDefault();
    assertEquals(result, plugin.batchImportReceivers(false, importData, nl, context));
    verifyDefault();
  }

  @Test
  public void testBatchImportReceivers_activeAdd() throws Exception {
    Map<String, String> result = new TreeMap<>();
    result.put("/my~name+tag@email.com", "active");
    String importData = "\r\n, \tMy Name </my~Name+Tag@email.com> \t,,,,";
    String nl = "My.Newsletter";
    DocumentReference nlDocRef = new DocumentReference(getXContext().getDatabase(), "My",
        "Newsletter");
    XWikiDocument doc1 = createDefaultMock(XWikiDocument.class);
    XWikiMessageTool messageTool = createDefaultMock(XWikiMessageTool.class);
    expect(messageTool.get(eq("cel_newsletter_subscriber_active"))).andReturn("active").once();
    XWikiContext context = mockContext(messageTool, doc1);
    expect(getMock(XWiki.class).generateRandomString(eq(16))).andReturn("abc");
    expect(getMock(XWiki.class).exists(eq("NewsletterReceivers.abc"), same(context)))
        .andReturn(false);
    expect(doc1.getObject(eq("Celements2.BlogConfigClass"))).andReturn(null);
    expect(doc1.getObject(eq("XWiki.ArticleClass"))).andReturn(null);
    expect(getMock(XWiki.class).getDocument(eq("NewsletterReceivers.abc"), same(context)))
        .andReturn(doc1)
        .times(2);
    XWikiDocument nlDoc = new XWikiDocument(nlDocRef);
    expect(getMock(XWiki.class).exists(eq(nl), same(context))).andReturn(true);
    expect(getMock(XWiki.class).getDocument(eq(nl), same(context))).andReturn(nlDoc);
    expect(doc1.getObject(eq("Celements.NewsletterReceiverClass"), eq("subscribed"), eq(nl), eq(
        false))).andReturn(null);
    BaseObject obj = new BaseObject();
    expect(doc1.newObject(eq("Celements.NewsletterReceiverClass"), same(context))).andReturn(obj);
    expect(doc1.getObject(eq("Celements.NewsletterReceiverClass"), eq("subscribed"), eq(nl), eq(
        false))).andReturn(obj);
    getMock(XWiki.class).saveDocument(same(doc1), same(context));
    expectLastCall();
    mockQuery("/my~name+tag@email.com", Collections.emptyList());
    replayDefault();
    assertEquals(result, plugin.batchImportReceivers(false, importData, nl, context));
    assertEquals("/my~name+tag@email.com", obj.getStringValue("email"));
    verifyDefault();
  }

  @Test
  public void testBatchImportReceivers_activeAddInactive() throws Exception {
    Map<String, String> result = new TreeMap<>();
    result.put("myname@email.com", "inactive");
    String importData = "\r\n,My Name <myName@email.com>,,,,";
    String nl = "My.Newsletter";
    DocumentReference nlDocRef = new DocumentReference(getXContext().getDatabase(), "My",
        "Newsletter");
    XWikiDocument doc1 = createDefaultMock(XWikiDocument.class);
    XWikiMessageTool messageTool = createDefaultMock(XWikiMessageTool.class);
    expect(messageTool.get(eq("cel_newsletter_subscriber_inactive"))).andReturn("inactive").once();
    XWikiContext context = mockContext(messageTool, doc1);
    expect(getMock(XWiki.class).exists(eq("NewsletterReceivers.abc"), same(context)))
        .andReturn(false).atLeastOnce();
    expect(doc1.getObject(eq("Celements2.BlogConfigClass"))).andReturn(null);
    expect(doc1.getObject(eq("XWiki.ArticleClass"))).andReturn(null);
    expect(getMock(XWiki.class).getDocument(eq("NewsletterReceivers.abc"), same(context)))
        .andReturn(doc1).atLeastOnce();
    XWikiDocument nlDoc = new XWikiDocument(nlDocRef);
    expect(getMock(XWiki.class).exists(eq(nl), same(context))).andReturn(true);
    expect(getMock(XWiki.class).getDocument(eq(nl), same(context))).andReturn(nlDoc);
    List<Object> list = new ArrayList<>();
    list.add("NewsletterReceivers.abc");
    BaseObject obj = new BaseObject();
    obj.setIntValue("isactive", 1);
    expect(doc1.getObject(eq("Celements.NewsletterReceiverClass"), eq("subscribed"), eq(nl), eq(
        false))).andReturn(obj).times(2);
    mockQuery("myname@email.com", list);
    getMock(XWiki.class).saveDocument(same(doc1), same(context));
    expectLastCall();
    replayDefault();
    assertEquals(result, plugin.batchImportReceivers(true, importData, nl, context));
    verifyDefault();
  }

  @Test
  public void testBatchImportReceivers_inactiveAddActive() throws Exception {
    Map<String, String> result = new TreeMap<>();
    result.put("myname@email.com", "inactive");
    String importData = "\r\n,My Name <myName@email.com>,,,,";
    String nl = "My.Newsletter";
    DocumentReference nlDocRef = new DocumentReference(getXContext().getDatabase(), "My",
        "Newsletter");
    XWikiDocument doc1 = createDefaultMock(XWikiDocument.class);
    XWikiMessageTool messageTool = createDefaultMock(XWikiMessageTool.class);
    expect(messageTool.get(eq("cel_newsletter_subscriber_inactive"))).andReturn("inactive").once();
    XWikiContext context = mockContext(messageTool, doc1);
    expect(getMock(XWiki.class).exists(eq("NewsletterReceivers.abc"), same(context)))
        .andReturn(false).atLeastOnce();
    expect(doc1.getObject(eq("Celements2.BlogConfigClass"))).andReturn(null);
    expect(doc1.getObject(eq("XWiki.ArticleClass"))).andReturn(null);
    expect(getMock(XWiki.class).getDocument(eq("NewsletterReceivers.abc"), same(context)))
        .andReturn(doc1).atLeastOnce();
    XWikiDocument nlDoc = new XWikiDocument(nlDocRef);
    expect(getMock(XWiki.class).exists(eq(nl), same(context))).andReturn(true);
    expect(getMock(XWiki.class).getDocument(eq(nl), same(context))).andReturn(nlDoc);
    List<Object> list = new ArrayList<>();
    list.add("NewsletterReceivers.abc");
    BaseObject obj = new BaseObject();
    obj.setIntValue("isactive", 0);
    expect(doc1.getObject(eq("Celements.NewsletterReceiverClass"), eq("subscribed"), eq(nl), eq(
        false))).andReturn(obj).times(2);
    mockQuery("myname@email.com", list);
    replayDefault();
    assertEquals(result, plugin.batchImportReceivers(false, importData, nl, context));
    assertEquals(0, obj.getIntValue("isactive"));
    verifyDefault();
  }

  @Test
  public void testBatchImportReceivers_inactiveAdd() throws Exception {
    Map<String, String> result = new TreeMap<>();
    result.put("myname@email.com", "inactive");
    List<String> invalidEntries = List.of("myName @email.com", "myName2@email",
        "a@example.coma@example.com", "a@example.com.", "First Last <a.@example.com>",
        "a@example.com1500", "text a@example.com text", "First Last <a@example.com>text");
    invalidEntries.forEach(entry -> result.put(entry, "invalid"));
    String importData = String.join(",\r\n", invalidEntries) + "\nmyName@email.com";
    String nl = "My.Newsletter";
    DocumentReference nlDocRef = new DocumentReference(getXContext().getDatabase(), "My",
        "Newsletter");
    XWikiDocument doc1 = createDefaultMock(XWikiDocument.class);
    XWikiMessageTool messageTool = createDefaultMock(XWikiMessageTool.class);
    expect(messageTool.get(eq("cel_newsletter_subscriber_invalid"))).andReturn("invalid")
        .times(invalidEntries.size());
    expect(messageTool.get(eq("cel_newsletter_subscriber_inactive"))).andReturn("inactive").once();
    XWikiContext context = mockContext(messageTool, doc1);
    expect(getMock(XWiki.class).generateRandomString(eq(16))).andReturn("abc");
    expect(getMock(XWiki.class).exists(eq("NewsletterReceivers.abc"), same(context)))
        .andReturn(false);
    expect(doc1.getObject(eq("Celements2.BlogConfigClass"))).andReturn(null);
    expect(doc1.getObject(eq("XWiki.ArticleClass"))).andReturn(null);
    expect(getMock(XWiki.class).getDocument(eq("NewsletterReceivers.abc"), same(context)))
        .andReturn(doc1)
        .times(2);
    XWikiDocument nlDoc = new XWikiDocument(nlDocRef);
    expect(getMock(XWiki.class).exists(eq(nl), same(context))).andReturn(true);
    expect(getMock(XWiki.class).getDocument(eq(nl), same(context))).andReturn(nlDoc);
    expect(doc1.getObject(eq("Celements.NewsletterReceiverClass"), eq("subscribed"), eq(nl), eq(
        false))).andReturn(null);
    BaseObject obj = new BaseObject();
    expect(doc1.newObject(eq("Celements.NewsletterReceiverClass"), same(context))).andReturn(obj);
    expect(doc1.getObject(eq("Celements.NewsletterReceiverClass"), eq("subscribed"), eq(nl), eq(
        false))).andReturn(obj);
    getMock(XWiki.class).saveDocument(same(doc1), same(context));
    expectLastCall();
    mockQuery("myname@email.com", Collections.emptyList());
    replayDefault();
    assertEquals(result, plugin.batchImportReceivers(true, importData, nl, context));
    verifyDefault();
  }

  @Test
  public void testSplitImportDataToEmailCandidates_one() {
    String importData = "\r\n,My Name <myName@email.com>,,,,";
    String[] result = plugin.splitImportDataToEmailCandidates(importData);
    List<String> resultList = new ArrayList<>();
    for (String string : result) {
      resultList.add(string);
    }
    assertTrue(resultList.contains("My Name <myName@email.com>"));
  }

  @Test
  public void testSplitImportDataToEmailCandidates_several() {
    String importData = "\r\n,myName @email.com,,,myName2@email\nmyName@email.com";
    String[] result = plugin.splitImportDataToEmailCandidates(importData);
    List<String> resultList = new ArrayList<>();
    for (String string : result) {
      resultList.add(string);
    }
    assertTrue(resultList.contains("myName @email.com"));
    assertTrue(resultList.contains("myName2@email"));
    assertTrue(resultList.contains("myName@email.com"));
  }

  // *************************************************************************************
  // HELPER
  // *************************************************************************************

  private XWikiContext mockContext(XWikiMessageTool messageTool, XWikiDocument doc) {
    XWikiContext context = createDefaultMock(XWikiContext.class);
    expect(context.getWiki()).andReturn(getMock(XWiki.class)).anyTimes();
    expect(context.getUser()).andReturn("XWiki.Admin").anyTimes();
    expect(context.getDoc()).andReturn(doc).anyTimes();
    if (messageTool != null) {
      expect(context.getMessageTool()).andReturn(messageTool).anyTimes();
    }
    return context;
  }

  private void mockQuery(String email, List<Object> result) throws Exception {
    Query queryMock = createDefaultMock(Query.class);
    expect(getMock(QueryManager.class).createQuery(
        "from doc.object(Celements.NewsletterReceiverClass) as nr where nr.email = :email",
        Query.XWQL)).andReturn(queryMock).atLeastOnce();
    expect(queryMock.bindValue("email", email))
        .andReturn(queryMock).anyTimes();
    expect(queryMock.execute()).andReturn(result).atLeastOnce();
  }

}
