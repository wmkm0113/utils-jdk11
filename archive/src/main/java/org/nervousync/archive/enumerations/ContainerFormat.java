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
 * <h2 class="en-US">Enumeration value of the archive container format</h2>
 * <h2 class="zh-CN">归档容器格式枚举值</h2>
 *
 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
 * @version $Revision: 1.0.0 $ $Date: Oct 26, 2026 09:37:28 $
 */
public enum ContainerFormat {
	/**
	 * <span class="en-US">ZIP</span>
	 * <span class="zh-CN">ZIP 归档格式</span>
	 */
	ZIP,
	/**
	 * <span class="en-US">TAR</span>
	 * <span class="zh-CN">TAR 归档格式</span>
	 */
	TAR,
	/**
	 * <span class="en-US">Seven z</span>
	 * <span class="zh-CN">7z 归档格式</span>
	 */
	SEVEN_Z
}
