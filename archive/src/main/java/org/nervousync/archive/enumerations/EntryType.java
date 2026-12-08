/*
 * Licensed to the Nervousync Studio (NSYC) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.nervousync.archive.enumerations;

/**
 * <h2 class="en-US">Enumeration value of the archive entry type</h2>
 * <h2 class="zh-CN">归档条目类型枚举值</h2>
 *
 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
 * @version $Revision: 1.0.0 $ $Date: Oct 26, 2026 09:37:28 $
 */
public enum EntryType {
	/**
	 * <span class="en-US">File</span>
	 * <span class="zh-CN">普通文件条目</span>
	 */
	FILE,
	/**
	 * <span class="en-US">Directory</span>
	 * <span class="zh-CN">目录条目</span>
	 */
	DIRECTORY,
	/**
	 * <span class="en-US">Symbolic link</span>
	 * <span class="zh-CN">符号链接条目</span>
	 */
	SYMBOLIC_LINK,
	/**
	 * <span class="en-US">Hard link</span>
	 * <span class="zh-CN">硬链接条目</span>
	 */
	HARD_LINK,
	/**
	 * <span class="en-US">Payload entry</span>
	 * <span class="zh-CN">正文数据条目</span>
	 */
	PAYLOAD,
	/**
	 * <span class="en-US">Unrecognized entry type</span>
	 * <span class="zh-CN">未识别的条目类型</span>
	 */
	UNKNOWN
}
